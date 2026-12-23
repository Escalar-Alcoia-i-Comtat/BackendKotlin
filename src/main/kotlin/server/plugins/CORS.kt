package server.plugins

import io.ktor.http.HttpHeaders
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.routing.Route

fun Route.configureCORS() {
    install(CORS) {
        allowHost("localhost:8080")
        allowHost("app.escalaralcoiaicomtat.org")
        allowHost("web.escalaralcoiaicomtat.org")

        // The web app sends its session in this header, see `VerifiedClientEndpointBase`
        allowHeader(HttpHeaders.Authorization)
    }
}
