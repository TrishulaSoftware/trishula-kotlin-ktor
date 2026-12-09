package com.trishula.netra

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.sql.Connection
import java.sql.DriverManager

private fun getDbConnection(): Connection {
    val host = System.getenv("DB_HOST") ?: "host.docker.internal"
    val port = System.getenv("DB_PORT") ?: "5432"
    val dbName = System.getenv("DB_NAME") ?: "postgres"
    val user = System.getenv("DB_USER") ?: "postgres"
    val pass = System.getenv("DB_PASSWORD") ?: "postgres"
    val url = "jdbc:postgresql://$host:$port/$dbName?connectTimeout=3"
    return DriverManager.getConnection(url, user, pass)
}

private fun escapeJson(s: String?): String {
    if (s == null) return "null"
    val escaped = s.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
    return "\"$escaped\""
}

private val VALID_TABLE_NAME = Regex("^[a-zA-Z_][a-zA-Z0-9_]*$")

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    println("Starting Trishula Ktor Microservice on port $port...")

    embeddedServer(CIO, port = port, host = "0.0.0.0") {
        routing {
            get("/") {
                val maxMem = Runtime.getRuntime().maxMemory() / (1024 * 1024)
                val jvm = System.getProperty("java.version")
                call.respondText(
                    """{"service":"trishula-kotlin-microservice","status":"online","engine":"ktor-cio","jvm":"$jvm","maxMemoryMb":$maxMem}""",
                    ContentType.Application.Json
                )
            }

            get("/health") {
                try {
                    getDbConnection().use { conn ->
                        conn.createStatement().use { stmt ->
                            val rs = stmt.executeQuery("SELECT version(), current_database(), current_user")
                            rs.next()
                            val version = escapeJson(rs.getString(1))
                            val db = rs.getString(2)
                            val user = rs.getString(3)
                            call.respondText(
                                """{"status":"healthy","postgres":"connected","database":"$db","user":"$user","version":$version}""",
                                ContentType.Application.Json,
                                HttpStatusCode.OK
                            )
                        }
                    }
                } catch (e: Exception) {
                    val msg = escapeJson(e.message ?: "Unknown error")
                    call.respondText(
                        """{"status":"degraded","postgres":"disconnected","error":$msg}""",
                        ContentType.Application.Json,
                        HttpStatusCode.ServiceUnavailable
                    )
                }
            }

            get("/db/tables") {
                try {
                    val tables = mutableListOf<String>()
                    getDbConnection().use { conn ->
                        conn.createStatement().use { stmt ->
                            val rs = stmt.executeQuery(
                                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name"
                            )
                            while (rs.next()) {
                                tables.add(escapeJson(rs.getString(1)))
                            }
                        }
                    }
                    call.respondText(
                        """{"schema":"public","tables":[${tables.joinToString(",")}]}""",
                        ContentType.Application.Json,
                        HttpStatusCode.OK
                    )
                } catch (e: Exception) {
                    val msg = escapeJson(e.message ?: "Unknown error")
                    call.respondText(
                        """{"error":$msg}""",
                        ContentType.Application.Json,
                        HttpStatusCode.ServiceUnavailable
                    )
                }
            }

            get("/db/table/{name}") {
                val tableName = call.parameters["name"] ?: ""
                if (!VALID_TABLE_NAME.matches(tableName)) {
                    call.respondText(
                        """{"error":"Invalid table name"}""",
                        ContentType.Application.Json,
                        HttpStatusCode.BadRequest
                    )
                    return@get
                }
                val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 20).coerceIn(1, 100)
                try {
                    val rows = mutableListOf<String>()
                    getDbConnection().use { conn ->
                        conn.prepareStatement("SELECT * FROM \"$tableName\" LIMIT ?").use { ps ->
                            ps.setInt(1, limit)
                            val rs = ps.executeQuery()
                            val meta = rs.metaData
                            val colCount = meta.columnCount
                            while (rs.next()) {
                                val fields = (1..colCount).map { i ->
                                    val col = meta.getColumnName(i)
                                    val valStr = rs.getString(i)
                                    "${escapeJson(col)}:${escapeJson(valStr)}"
                                }
                                rows.add("{${fields.joinToString(",")}}")
                            }
                        }
                    }
                    call.respondText(
                        """{"table":"$tableName","count":${rows.size},"rows":[${rows.joinToString(",")}]}""",
                        ContentType.Application.Json,
                        HttpStatusCode.OK
                    )
                } catch (e: Exception) {
                    val msg = escapeJson(e.message ?: "Unknown error")
                    call.respondText(
                        """{"error":$msg}""",
                        ContentType.Application.Json,
                        HttpStatusCode.BadRequest
                    )
                }
            }

            get("/db/count/{name}") {
                val tableName = call.parameters["name"] ?: ""
                if (!VALID_TABLE_NAME.matches(tableName)) {
                    call.respondText(
                        """{"error":"Invalid table name"}""",
                        ContentType.Application.Json,
                        HttpStatusCode.BadRequest
                    )
                    return@get
                }
                try {
                    getDbConnection().use { conn ->
                        conn.createStatement().use { stmt ->
                            val rs = stmt.executeQuery("SELECT COUNT(*) FROM \"$tableName\"")
                            rs.next()
                            val count = rs.getLong(1)
                            call.respondText(
                                """{"table":"$tableName","rowCount":$count}""",
                                ContentType.Application.Json,
                                HttpStatusCode.OK
                            )
                        }
                    }
                } catch (e: Exception) {
                    val msg = escapeJson(e.message ?: "Unknown error")
                    call.respondText(
                        """{"error":$msg}""",
                        ContentType.Application.Json,
                        HttpStatusCode.BadRequest
                    )
                }
            }
        }
    }.start(wait = true)
}
