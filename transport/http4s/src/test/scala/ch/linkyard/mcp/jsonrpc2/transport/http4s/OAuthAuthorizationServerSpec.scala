package ch.linkyard.mcp.jsonrpc2.transport.http4s

import ch.linkyard.mcp.jsonrpc2.transport.http4s.OAuthAuthorizationServer.Scopes
import io.circe.Json
import io.circe.parser.parse
import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

class OAuthAuthorizationServerSpec extends AnyFunSpec with Matchers:
  private def json(s: String): Json = parse(s).toOption.get

  private val upstream = json("""{
    "issuer": "https://idp.example.com",
    "authorization_endpoint": "https://idp.example.com/auth",
    "scopes_supported": ["openid", "profile", "email", "roles", "offline_access"]
  }""")

  describe("OAuthAuthorizationServer.replaceScopes") {
    it("Keep leaves the upstream document unchanged") {
      OAuthAuthorizationServer.replaceScopes(upstream, Scopes.Keep) shouldBe upstream
    }

    it("Keep leaves a document without scopes_supported unchanged") {
      val noScopes = json("""{"issuer": "https://idp.example.com"}""")
      OAuthAuthorizationServer.replaceScopes(noScopes, Scopes.Keep) shouldBe noScopes
    }

    it("Replace sets scopes_supported to the given list") {
      val result = OAuthAuthorizationServer.replaceScopes(upstream, Scopes.Replace(List("openid", "files:read")))
      result.hcursor.get[String]("issuer") shouldBe Right("https://idp.example.com")
      result.hcursor.get[List[String]]("scopes_supported") shouldBe Right(List("openid", "files:read"))
    }

    it("Replace with Nil sets scopes_supported to an empty list") {
      val result = OAuthAuthorizationServer.replaceScopes(upstream, Scopes.Replace(Nil))
      result.hcursor.get[List[String]]("scopes_supported") shouldBe Right(Nil)
    }

    it("Replace adds scopes_supported when the upstream has none") {
      val noScopes = json("""{"issuer": "https://idp.example.com"}""")
      val result = OAuthAuthorizationServer.replaceScopes(noScopes, Scopes.Replace(List("openid")))
      result.hcursor.get[List[String]]("scopes_supported") shouldBe Right(List("openid"))
    }

    it("Drop omits scopes_supported") {
      val result = OAuthAuthorizationServer.replaceScopes(upstream, Scopes.Drop)
      result.hcursor.get[String]("issuer") shouldBe Right("https://idp.example.com")
      result.hcursor.downField("scopes_supported").succeeded shouldBe false
    }

    it("Drop is a no-op when the upstream has no scopes_supported") {
      val noScopes = json("""{"issuer": "https://idp.example.com"}""")
      OAuthAuthorizationServer.replaceScopes(noScopes, Scopes.Drop) shouldBe noScopes
    }
  }
