package server.endpoints.files

import ServerDatabase
import database.entity.Sector
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.server.response.header
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondOutputStream
import io.ktor.server.routing.RoutingContext
import server.endpoints.VerifiedClientEndpointBase
import server.error.Errors
import server.response.respondFailure
import utils.ImageUtils

/**
 * The image of a sector, only for verified clients. Accepts the `width` and `height` query parameters.
 */
object SectorImageEndpoint : VerifiedClientEndpointBase("/sector/{sectorId}/image") {
    override suspend fun RoutingContext.endpoint() {
        val sectorId = call.parameters["sectorId"]?.toIntOrNull() ?: return respondFailure(Errors.InvalidData)

        val width = call.request.queryParameters["width"]?.toIntOrNull()
        val height = call.request.queryParameters["height"]?.toIntOrNull()

        val (found, file) = ServerDatabase.instance.query {
            val sector = Sector.findById(sectorId) ?: return@query false to null
            true to runCatching { sector.image }.getOrNull()
        }
        if (!found) return respondFailure(Errors.ObjectNotFound)
        if (file == null) return respondFailure(Errors.FileNotFound)

        // Neither Cloudflare nor browsers must keep a copy: apps do their own caching
        call.response.header(HttpHeaders.CacheControl, "private, no-store")

        if ((width != null || height != null) && ImageUtils.isExtensionSupported(file.extension)) {
            call.respondOutputStream(ContentType("image", if (file.extension == "jpg") "jpeg" else file.extension.lowercase())) {
                ImageUtils.scale(file, width, height, this, format = file.extension)
            }
        } else {
            call.respondFile(file)
        }
    }
}
