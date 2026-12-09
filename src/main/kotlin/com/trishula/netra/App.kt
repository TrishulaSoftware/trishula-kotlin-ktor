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
                            val version = rs.getString(1).replace("\"", "\\\"")
                            val db = rs.getString(2)
                            val user = rs.getString(3)
                            call.respondText(
                                """{"status":"healthy","postgres":"connected","database":"$db","user":"$user","version":"$version"}""",
                                ContentType.Application.Json,
                                HttpStatusCode.OK
                            )
                        }
                    }
                } catch (e: Exception) {
                    val msg = (e.message ?: "Unknown error").replace("\"", "\\\"").replace("\n", " ")
                    call.respondText(
                        """{"status":"degraded","postgres":"disconnected","error":"$msg"}""",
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
                                tables.add("\"${rs.getString(1)}\"")
                            }
                        }
                    }
                    call.respondText(
                        """{"schema":"public","tables":[${tables.joinToString(",")}]}""",
                        ContentType.Application.Json,
                        HttpStatusCode.OK
                    )
                } catch (e: Exception) {
                    val msg = (e.message ?: "Unknown error").replace("\"", "\\\"").replace("\n", " ")
                    call.respondText(
                        """{"error":"$msg"}""",
                        ContentType.Application.Json,
                        HttpStatusCode.ServiceUnavailable
                    )
                }
            }
        }
    }.start(wait = true)
}
