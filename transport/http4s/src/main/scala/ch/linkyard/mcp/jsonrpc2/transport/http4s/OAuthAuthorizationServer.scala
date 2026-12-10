package ch.linkyard.mcp.jsonrpc2.transport.http4s

import cats.effect.IO
import cats.effect.kernel.Resource
import io.circe.Json
import io.circe.syntax.*
import org.http4s.*
import org.http4s.circe.*
import org.http4s.client.Client
import org.http4s.dsl.io.*
import org.http4s.server.middleware.CORS

/** For oidc server that do not support the .well-known/oauth-authorization-server.
  *
  * Limitation: this re-serves the metadata of an upstream server under the host of the MCP server, but the `issuer` in
  * it still names the upstream server. Clients that follow the MCP specification (2026-07-28) check that the `issuer`
  * equals the issuer used to build the well-known URL and will reject this document. Prefer pointing
  * `OAuthMiddleware.authorizationServers` directly to the upstream authorization server.
  */
class OAuthAuthorizationServer(authConfig: IO[Json]):
  def route = wellKnownRoutes

  def rootUri: Uri = Uri(None, None, Root, Query.empty, None)

  private def wellKnownRoutes: HttpRoutes[IO] = CORS.policy.withAllowOriginAll(HttpRoutes.of {
    case GET -> Root / ".well-known" / "oauth-authorization-server" =>
      Ok(authConfig)
  })

object OAuthAuthorizationServer:
  /** How to treat upstream `scopes_supported` (realm-wide on Keycloak). */
  enum Scopes:
    /** Keep the upstream list. */
    case Keep
    /** Advertise these scopes instead. */
    case Replace(scopes: List[String])
    /** Omit `scopes_supported`. Clients use the protected resource metadata. */
    case Drop

  /** @param scopes
    *   `Keep` (default) copies upstream `scopes_supported`. `Replace` sets the scopes of this client. `Drop` omits the
    *   field.
    */
  def fromOidcServer(root: Uri, scopes: Scopes = Scopes.Keep)(using
    client: Client[IO]
  ): Resource[IO, OAuthAuthorizationServer] =
    def fetchConfig =
      val req = Request[IO](
        method = GET,
        uri = root / ".well-known" / "openid-configuration",
      )
      client.expect[Json](req).map(replaceScopes(_, scopes))
    Resource.pure(OAuthAuthorizationServer(fetchConfig))

  private[http4s] def replaceScopes(upstream: Json, scopes: Scopes): Json =
    scopes match
      case Scopes.Keep              => upstream
      case Scopes.Drop              => upstream.mapObject(_.remove("scopes_supported"))
      case Scopes.Replace(replaced) =>
        upstream.mapObject(_.remove("scopes_supported"))
          .deepMerge(Json.obj("scopes_supported" -> replaced.asJson))
