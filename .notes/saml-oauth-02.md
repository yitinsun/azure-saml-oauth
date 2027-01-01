# Azure SAML 2.0 and OAuth 2.0 — local IdP and token validation

This note continues `.notes/saml-oauth-01.md`. Microsoft Entra ID remains the production identity provider and authorization server. For offline SAML work, a local OpenSAML 5 IdP on port `8080` issues the same assertion shape the SP already validates. OAuth 2.0 access tokens still come from an authorization server: Entra ID in the default profile, or a local Spring Authorization Server on port `8082` in the `local` profile.

The SP stays on port `8081`. The React UI stays on port `5173`. Registration ID stays `azure`. The Entra role claim URI stays `http://schemas.microsoft.com/ws/2008/06/identity/claims/role`.

## Stack additions

| Part | Choice |
| --- | --- |
| Local SAML IdP | Spring Boot 4.2.1, OpenSAML 5.2.3, port `8080` |
| Local OAuth AS | Spring Boot 4.2.1, `spring-boot-starter-security-oauth2-authorization-server`, port `8082` |
| SP profiles | default = Entra ID metadata and JWKS. `local` = IdP `8080` and AS `8082` |
| Access token | JWT with `iss`, `aud`, `exp`, and scopes. Held in JavaScript memory |

## 1. Local topology

```text
[ React 19.3  :5173 ]
   |  SAML: /saml2/authenticate/azure  ->  SP :8081  ->  IdP
   |  OAuth: Authorization Code + PKCE  ->  Entra ID or local AS :8082
   |  API: Authorization Bearer, token in memory
   v
[ Spring Boot SP + Resource Server  :8081 ]
   |  default profile: Entra SAML metadata + Entra JWKS
   |  local profile:   http://localhost:8080 metadata + http://localhost:8082 JWKS
   v
[ Local IdP :8080 ]     [ Entra ID or local AS :8082 ]
```

ACS, entity ID, and SLO URLs stay on the Vite origin, matching note 01:

| Setting | Value |
| --- | --- |
| SP entity ID | `http://localhost:5173/saml2/service-provider-metadata/azure` |
| ACS | `http://localhost:5173/login/saml2/sso/azure` |
| SP SLO | `http://localhost:5173/logout/saml2/slo` |
| Local IdP metadata | `http://localhost:8080/saml2/idp/metadata` |
| Local IdP SSO | `http://localhost:8080/saml2/idp/sso` |
| Local IdP SLO | `http://localhost:8080/saml2/idp/slo` |

Start the local IdP before the SP. The SP loads `metadata-uri` at startup.

## 2. Local SAML IdP (`idp-server`, port `8080`)

The IdP accepts SP-initiated SSO, reads `AuthnRequest`, and POSTs a signed `SAMLResponse` to the ACS. `InResponseTo` is the `AuthnRequest` ID. The assertion carries the Entra role claim.

### 2.1 `idp-server/pom.xml`

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.2.1</version>
    </parent>

    <groupId>com.yitinsun</groupId>
    <artifactId>azure-saml-oauth-idp</artifactId>
    <version>1.0.0</version>

    <properties>
        <java.version>21</java.version>
    </properties>

    <repositories>
        <repository>
            <id>shibboleth-releases</id>
            <name>Shibboleth Releases Repository</name>
            <url>https://build.shibboleth.net/maven/releases/</url>
            <snapshots>
                <enabled>false</enabled>
            </snapshots>
        </repository>
    </repositories>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc</artifactId>
        </dependency>
        <dependency>
            <groupId>org.opensaml</groupId>
            <artifactId>opensaml-saml-impl</artifactId>
            <version>5.2.3</version>
        </dependency>
        <dependency>
            <groupId>org.opensaml</groupId>
            <artifactId>opensaml-xmlsec-impl</artifactId>
            <version>5.2.3</version>
        </dependency>
    </dependencies>
</project>
```

### 2.2 Generate the IdP signing key

```powershell
New-Item -ItemType Directory -Force -Path src\main\resources\credentials
openssl req -x509 -newkey rsa:3072 -nodes -days 825 `
  -subj "/CN=azure-saml-oauth-idp" `
  -keyout src\main\resources\credentials\idp.key `
  -out src\main\resources\credentials\idp.crt
openssl pkcs8 -topk8 -nocrypt `
  -in src\main\resources\credentials\idp.key `
  -out src\main\resources\credentials\idp.pk8
Move-Item -Force src\main\resources\credentials\idp.pk8 src\main\resources\credentials\idp.key
```

Keep `idp.key` out of git.

### 2.3 `idp-server/src/main/resources/application.yml`

```yaml
server:
  port: 8080

idp:
  entity-id: http://localhost:8080/saml2/idp/metadata
  sso-url: http://localhost:8080/saml2/idp/sso
  slo-url: http://localhost:8080/saml2/idp/slo
  sp-acs-url: http://localhost:5173/login/saml2/sso/azure
  sp-slo-url: http://localhost:5173/logout/saml2/slo
  sp-entity-id: http://localhost:5173/saml2/service-provider-metadata/azure
  key-location: classpath:credentials/idp.key
  cert-location: classpath:credentials/idp.crt
```

### 2.4 `IdpApplication.java`

```java
package com.yitinsun.idp;

import org.opensaml.core.config.InitializationService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class IdpApplication {

    public static void main(String[] args) throws Exception {
        InitializationService.initialize();
        SpringApplication.run(IdpApplication.class, args);
    }
}
```

### 2.5 `SamlCodec.java`

HTTP-Redirect `SAMLRequest` values are Base64 plus raw DEFLATE. HTTP-POST values are Base64 only.

```java
package com.yitinsun.idp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.LogoutRequest;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

public final class SamlCodec {

    private SamlCodec() {}

    public static AuthnRequest parseAuthnRequest(String encoded, boolean redirectBinding) throws Exception {
        return (AuthnRequest) unmarshall(decode(encoded, redirectBinding));
    }

    public static LogoutRequest parseLogoutRequest(String encoded, boolean redirectBinding) throws Exception {
        return (LogoutRequest) unmarshall(decode(encoded, redirectBinding));
    }

    private static byte[] decode(String encoded, boolean redirectBinding) throws Exception {
        byte[] raw = Base64.getDecoder().decode(encoded);
        if (!redirectBinding) {
            return raw;
        }
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(raw), new Inflater(true));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            in.transferTo(out);
            return out.toByteArray();
        }
    }

    private static Object unmarshall(byte[] xml) throws Exception {
        Document document = XMLObjectProviderRegistrySupport.getParserPool()
            .parse(new ByteArrayInputStream(xml));
        Element element = document.getDocumentElement();
        Unmarshaller unmarshaller = XMLObjectProviderRegistrySupport.getUnmarshallerFactory()
            .getUnmarshaller(element);
        return unmarshaller.unmarshall(element);
    }

    public static String pemBody(String pem, String label) {
        return pem.replace("-----BEGIN " + label + "-----", "")
            .replace("-----END " + label + "-----", "")
            .replaceAll("\\s+", "");
    }

    public static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    public static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
```

### 2.6 `SamlIdpController.java`

```java
package com.yitinsun.idp;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.opensaml.core.xml.XMLObjectBuilderFactory;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.core.xml.schema.impl.XSStringBuilder;
import org.opensaml.saml.common.SAMLObjectBuilder;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.AttributeStatement;
import org.opensaml.saml.saml2.core.AttributeValue;
import org.opensaml.saml.saml2.core.Audience;
import org.opensaml.saml.saml2.core.AudienceRestriction;
import org.opensaml.saml.saml2.core.AuthnContext;
import org.opensaml.saml.saml2.core.AuthnContextClassRef;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.AuthnStatement;
import org.opensaml.saml.saml2.core.Conditions;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.LogoutRequest;
import org.opensaml.saml.saml2.core.LogoutResponse;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.Subject;
import org.opensaml.saml.saml2.core.SubjectConfirmation;
import org.opensaml.saml.saml2.core.SubjectConfirmationData;
import org.opensaml.security.credential.BasicCredential;
import org.opensaml.security.credential.CredentialSupport;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.impl.SignatureBuilder;
import org.opensaml.xmlsec.signature.support.SignatureConstants;
import org.opensaml.xmlsec.signature.support.Signer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.w3c.dom.Element;

@RestController
@RequestMapping("/saml2/idp")
public class SamlIdpController {

    static final String ENTRA_ROLE_CLAIM =
            "http://schemas.microsoft.com/ws/2008/06/identity/claims/role";

    @Value("${idp.entity-id}") private String entityId;
    @Value("${idp.sso-url}") private String ssoUrl;
    @Value("${idp.slo-url}") private String sloUrl;
    @Value("${idp.sp-acs-url}") private String spAcsUrl;
    @Value("${idp.sp-slo-url}") private String spSloUrl;
    @Value("${idp.sp-entity-id}") private String spEntityId;
    @Value("${idp.key-location}") private Resource keyResource;
    @Value("${idp.cert-location}") private Resource certResource;

    @GetMapping(value = "/metadata", produces = MediaType.APPLICATION_XML_VALUE)
    public String metadata() throws Exception {
        String certBody = SamlCodec.pemBody(
            SamlCodec.utf8(certResource.getInputStream().readAllBytes()), "CERTIFICATE");
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <EntityDescriptor xmlns="urn:oasis:names:tc:SAML:2.0:metadata" entityID="%s">
              <IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                    <X509Data><X509Certificate>%s</X509Certificate></X509Data>
                  </KeyInfo>
                </KeyDescriptor>
                <SingleLogoutService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="%s"/>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="%s"/>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect" Location="%s"/>
              </IDPSSODescriptor>
            </EntityDescriptor>
            """.formatted(entityId, certBody, sloUrl, ssoUrl, ssoUrl);
    }

    @RequestMapping(value = "/sso", method = {RequestMethod.GET, RequestMethod.POST},
            produces = MediaType.TEXT_HTML_VALUE)
    public String ssoLoginForm(
            @RequestParam(name = "SAMLRequest", required = false) String samlRequest,
            @RequestParam(name = "RelayState", required = false, defaultValue = "/") String relayState,
            jakarta.servlet.http.HttpServletRequest request) throws Exception {
        String inResponseTo = "";
        if (samlRequest != null && !samlRequest.isBlank()) {
            boolean redirect = "GET".equalsIgnoreCase(request.getMethod());
            AuthnRequest authnRequest = SamlCodec.parseAuthnRequest(samlRequest, redirect);
            inResponseTo = authnRequest.getID();
        }
        return """
            <!doctype html>
            <html><body>
              <h2>Local SAML IdP (port 8080)</h2>
              <form method="post" action="/saml2/idp/issue">
                <input type="hidden" name="relayState" value="%s"/>
                <input type="hidden" name="inResponseTo" value="%s"/>
                <label>Username: <input name="username" value="admin@examplecorp.com"/></label><br/>
                <label>Role:
                  <select name="role">
                    <option value="app-admin">app-admin</option>
                    <option value="app-user">app-user</option>
                  </select>
                </label><br/>
                <button type="submit">Issue signed SAMLResponse</button>
              </form>
            </body></html>
            """.formatted(SamlCodec.escapeHtml(relayState), SamlCodec.escapeHtml(inResponseTo));
    }

    @PostMapping(value = "/issue", produces = MediaType.TEXT_HTML_VALUE)
    public String issueAssertion(
            @RequestParam String username,
            @RequestParam String role,
            @RequestParam(defaultValue = "/") String relayState,
            @RequestParam(required = false) String inResponseTo) throws Exception {
        Response response = buildSignedResponse(username, role, inResponseTo);
        String xml = marshallAndSign(response, response.getSignature());
        String b64 = Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
        return postForm(spAcsUrl, "SAMLResponse", b64, relayState);
    }

    @RequestMapping(value = "/slo", method = {RequestMethod.GET, RequestMethod.POST},
            produces = MediaType.TEXT_HTML_VALUE)
    public String slo(
            @RequestParam(name = "SAMLRequest", required = false) String samlRequest,
            @RequestParam(name = "RelayState", required = false, defaultValue = "/") String relayState,
            jakarta.servlet.http.HttpServletRequest request) throws Exception {
        String inResponseTo = "";
        if (samlRequest != null && !samlRequest.isBlank()) {
            boolean redirect = "GET".equalsIgnoreCase(request.getMethod());
            LogoutRequest logoutRequest = SamlCodec.parseLogoutRequest(samlRequest, redirect);
            inResponseTo = logoutRequest.getID();
        }
        LogoutResponse logoutResponse = buildSignedLogoutResponse(inResponseTo);
        String xml = marshallAndSign(logoutResponse, logoutResponse.getSignature());
        String b64 = Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
        return postForm(spSloUrl, "SAMLResponse", b64, relayState);
    }

    private Response buildSignedResponse(String username, String role, String inResponseTo) throws Exception {
        XMLObjectBuilderFactory bf = XMLObjectProviderRegistrySupport.getBuilderFactory();
        Instant now = Instant.now();

        Response response = ((SAMLObjectBuilder<Response>) bf.getBuilder(Response.DEFAULT_ELEMENT_NAME)).buildObject();
        response.setID("_" + UUID.randomUUID());
        response.setIssueInstant(now);
        response.setVersion(SAMLVersion.VERSION_20);
        response.setDestination(spAcsUrl);
        if (inResponseTo != null && !inResponseTo.isBlank()) {
            response.setInResponseTo(inResponseTo);
        }
        response.setIssuer(issuer(bf));

        Status status = ((SAMLObjectBuilder<Status>) bf.getBuilder(Status.DEFAULT_ELEMENT_NAME)).buildObject();
        StatusCode code = ((SAMLObjectBuilder<StatusCode>) bf.getBuilder(StatusCode.DEFAULT_ELEMENT_NAME)).buildObject();
        code.setValue(StatusCode.SUCCESS);
        status.setStatusCode(code);
        response.setStatus(status);

        Assertion assertion = ((SAMLObjectBuilder<Assertion>) bf.getBuilder(Assertion.DEFAULT_ELEMENT_NAME)).buildObject();
        assertion.setID("_" + UUID.randomUUID());
        assertion.setIssueInstant(now);
        assertion.setVersion(SAMLVersion.VERSION_20);
        assertion.setIssuer(issuer(bf));

        Subject subject = ((SAMLObjectBuilder<Subject>) bf.getBuilder(Subject.DEFAULT_ELEMENT_NAME)).buildObject();
        NameID nameId = ((SAMLObjectBuilder<NameID>) bf.getBuilder(NameID.DEFAULT_ELEMENT_NAME)).buildObject();
        nameId.setValue(username);
        nameId.setFormat(NameID.UNSPECIFIED);
        subject.setNameID(nameId);

        SubjectConfirmation sc = ((SAMLObjectBuilder<SubjectConfirmation>) bf.getBuilder(SubjectConfirmation.DEFAULT_ELEMENT_NAME)).buildObject();
        sc.setMethod(SubjectConfirmation.METHOD_BEARER);
        SubjectConfirmationData scd = ((SAMLObjectBuilder<SubjectConfirmationData>) bf.getBuilder(SubjectConfirmationData.DEFAULT_ELEMENT_NAME)).buildObject();
        scd.setRecipient(spAcsUrl);
        scd.setNotOnOrAfter(now.plusSeconds(300));
        if (inResponseTo != null && !inResponseTo.isBlank()) {
            scd.setInResponseTo(inResponseTo);
        }
        sc.setSubjectConfirmationData(scd);
        subject.getSubjectConfirmations().add(sc);
        assertion.setSubject(subject);

        Conditions conditions = ((SAMLObjectBuilder<Conditions>) bf.getBuilder(Conditions.DEFAULT_ELEMENT_NAME)).buildObject();
        conditions.setNotBefore(now.minusSeconds(60));
        conditions.setNotOnOrAfter(now.plusSeconds(300));
        AudienceRestriction ar = ((SAMLObjectBuilder<AudienceRestriction>) bf.getBuilder(AudienceRestriction.DEFAULT_ELEMENT_NAME)).buildObject();
        Audience audience = ((SAMLObjectBuilder<Audience>) bf.getBuilder(Audience.DEFAULT_ELEMENT_NAME)).buildObject();
        audience.setURI(spEntityId);
        ar.getAudiences().add(audience);
        conditions.getAudienceRestrictions().add(ar);
        assertion.setConditions(conditions);

        AuthnStatement authn = ((SAMLObjectBuilder<AuthnStatement>) bf.getBuilder(AuthnStatement.DEFAULT_ELEMENT_NAME)).buildObject();
        authn.setAuthnInstant(now);
        AuthnContext ctx = ((SAMLObjectBuilder<AuthnContext>) bf.getBuilder(AuthnContext.DEFAULT_ELEMENT_NAME)).buildObject();
        AuthnContextClassRef ref = ((SAMLObjectBuilder<AuthnContextClassRef>) bf.getBuilder(AuthnContextClassRef.DEFAULT_ELEMENT_NAME)).buildObject();
        ref.setURI(AuthnContext.PASSWORD_AUTHN_CTX);
        ctx.setAuthnContextClassRef(ref);
        authn.setAuthnContext(ctx);
        assertion.getAuthnStatements().add(authn);

        AttributeStatement attrStmt = ((SAMLObjectBuilder<AttributeStatement>) bf.getBuilder(AttributeStatement.DEFAULT_ELEMENT_NAME)).buildObject();
        Attribute attr = ((SAMLObjectBuilder<Attribute>) bf.getBuilder(Attribute.DEFAULT_ELEMENT_NAME)).buildObject();
        attr.setName(ENTRA_ROLE_CLAIM);
        XSString val = ((XSStringBuilder) bf.getBuilder(XSString.TYPE_NAME))
            .buildObject(AttributeValue.DEFAULT_ELEMENT_NAME, XSString.TYPE_NAME);
        val.setValue(role);
        attr.getAttributeValues().add(val);
        attrStmt.getAttributes().add(attr);
        assertion.getAttributeStatements().add(attrStmt);

        response.getAssertions().add(assertion);
        response.setSignature(newSignature());
        return response;
    }

    private LogoutResponse buildSignedLogoutResponse(String inResponseTo) throws Exception {
        XMLObjectBuilderFactory bf = XMLObjectProviderRegistrySupport.getBuilderFactory();
        LogoutResponse logoutResponse = ((SAMLObjectBuilder<LogoutResponse>) bf.getBuilder(LogoutResponse.DEFAULT_ELEMENT_NAME)).buildObject();
        logoutResponse.setID("_" + UUID.randomUUID());
        logoutResponse.setIssueInstant(Instant.now());
        logoutResponse.setVersion(SAMLVersion.VERSION_20);
        logoutResponse.setDestination(spSloUrl);
        if (inResponseTo != null && !inResponseTo.isBlank()) {
            logoutResponse.setInResponseTo(inResponseTo);
        }
        logoutResponse.setIssuer(issuer(bf));
        Status status = ((SAMLObjectBuilder<Status>) bf.getBuilder(Status.DEFAULT_ELEMENT_NAME)).buildObject();
        StatusCode code = ((SAMLObjectBuilder<StatusCode>) bf.getBuilder(StatusCode.DEFAULT_ELEMENT_NAME)).buildObject();
        code.setValue(StatusCode.SUCCESS);
        status.setStatusCode(code);
        logoutResponse.setStatus(status);
        logoutResponse.setSignature(newSignature());
        return logoutResponse;
    }

    private Issuer issuer(XMLObjectBuilderFactory bf) {
        Issuer issuer = ((SAMLObjectBuilder<Issuer>) bf.getBuilder(Issuer.DEFAULT_ELEMENT_NAME)).buildObject();
        issuer.setValue(entityId);
        return issuer;
    }

    private Signature newSignature() throws Exception {
        Signature signature = new SignatureBuilder().buildObject();
        BasicCredential credential = new BasicCredential(loadCertificate());
        credential.setPrivateKey(loadPrivateKey());
        signature.setSigningCredential(credential);
        signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
        signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        CredentialSupport.populateKeyInfo(signature, credential);
        return signature;
    }

    private String marshallAndSign(org.opensaml.core.xml.XMLObject object, Signature signature) throws Exception {
        Marshaller marshaller = XMLObjectProviderRegistrySupport.getMarshallerFactory().getMarshaller(object);
        Element element = marshaller.marshall(object);
        Signer.signObject(signature);
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(element), new StreamResult(writer));
        return writer.toString();
    }

    private String postForm(String action, String field, String value, String relayState) {
        return """
            <!doctype html>
            <html><body onload="document.forms[0].submit()">
              <form method="post" action="%s">
                <input type="hidden" name="%s" value="%s"/>
                <input type="hidden" name="RelayState" value="%s"/>
                <noscript><button type="submit">Continue</button></noscript>
              </form>
            </body></html>
            """.formatted(
                SamlCodec.escapeHtml(action),
                field,
                value,
                SamlCodec.escapeHtml(relayState));
    }

    private PrivateKey loadPrivateKey() throws Exception {
        String pem = SamlCodec.pemBody(
            SamlCodec.utf8(keyResource.getInputStream().readAllBytes()), "PRIVATE KEY");
        byte[] decoded = Base64.getDecoder().decode(pem);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decoded));
    }

    private X509Certificate loadCertificate() throws Exception {
        String pem = SamlCodec.pemBody(
            SamlCodec.utf8(certResource.getInputStream().readAllBytes()), "CERTIFICATE");
        byte[] der = Base64.getDecoder().decode(pem);
        return (X509Certificate) CertificateFactory.getInstance("X.509")
            .generateCertificate(new java.io.ByteArrayInputStream(der));
    }
}
```

The IdP signs the `Response`. Spring Security accepts a signed response or signed assertions. Each `Issuer` is a new XML object.

## 3. SP `local` profile

Add `backend/src/main/resources/application-local.yml`:

```yaml
spring:
  security:
    saml2:
      relyingparty:
        registration:
          azure:
            assertingparty:
              metadata-uri: http://localhost:8080/saml2/idp/metadata
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8082
          audiences: api://control-center-registration
```

Start the SP with `--spring.profiles.active=local`. The default profile in note 01 still points at Entra ID.

`GET /api/auth/me` stays on the SAML session chain. `GET /api/registrations/**` stays on the Bearer JWT chain. Scope `registration.read` maps to `SCOPE_registration.read`. Scope `registration.admin` maps to `SCOPE_registration.admin`.

## 4. Local OAuth 2.0 authorization server (`auth-server`, port `8082`)

The SPA obtains tokens with Authorization Code + PKCE. The SP validates those JWTs. The local AS writes `iss`, `aud`, and scopes. It also copies scopes into `scp` so the controller from note 01 can read one claim name in both profiles.

### 4.1 `auth-server/pom.xml`

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.2.1</version>
    </parent>
    <groupId>com.yitinsun</groupId>
    <artifactId>azure-saml-oauth-as</artifactId>
    <version>1.0.0</version>
    <properties>
        <java.version>21</java.version>
    </properties>
    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security-oauth2-authorization-server</artifactId>
        </dependency>
    </dependencies>
</project>
```

### 4.2 `auth-server/src/main/resources/application.yml`

```yaml
server:
  port: 8082
```

### 4.3 `AuthorizationServerConfig.java`

```java
package com.yitinsun.authserver;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.UUID;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class AuthorizationServerConfig {

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .oauth2AuthorizationServer(authorizationServer -> {
                http.securityMatcher(authorizationServer.getEndpointsMatcher());
                authorizationServer.oidc(Customizer.withDefaults());
            })
            .cors(Customizer.withDefaults())
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            .exceptionHandling(errors -> errors
                .defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint("/login"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            .formLogin(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(java.util.List.of("http://localhost:5173"));
        config.setAllowedMethods(java.util.List.of("GET", "POST"));
        config.setAllowedHeaders(java.util.List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/oauth2/token", config);
        source.registerCorsConfiguration("/oauth2/jwks", config);
        return source;
    }

    @Bean
    RegisteredClientRepository registeredClientRepository(PasswordEncoder passwordEncoder) {
        RegisteredClient spa = RegisteredClient.withId(UUID.randomUUID().toString())
            .clientId("control-center-registration-ui")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
            .redirectUri("http://localhost:5173")
            .scope(OidcScopes.OPENID)
            .scope("registration.read")
            .scope("registration.admin")
            .clientSettings(ClientSettings.builder().requireProofKey(true).build())
            .build();
        return new InMemoryRegisteredClientRepository(spa);
    }

    @Bean
    UserDetailsService users(PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(
            User.withUsername("admin@examplecorp.com")
                .password(passwordEncoder.encode("local-only"))
                .roles("ADMIN")
                .build());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    JWKSource<SecurityContext> jwkSource() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        KeyPair keyPair = generator.generateKeyPair();
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
            .privateKey((RSAPrivateKey) keyPair.getPrivate())
            .keyID(UUID.randomUUID().toString())
            .build();
        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    @Bean
    JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings() {
        return AuthorizationServerSettings.builder()
            .issuer("http://localhost:8082")
            .build();
    }

    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer() {
        return context -> {
            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                context.getClaims().audience(java.util.List.of("api://control-center-registration"));
                context.getClaims().claim("scp", String.join(" ", context.getAuthorizedScopes()));
            }
        };
    }
}
```

The public SPA client uses PKCE and no client secret. Access tokens carry `aud=api://control-center-registration` and `scp`. The SP resource server maps both `scope` and `scp` to `SCOPE_` authorities. CORS on `/oauth2/token` allows the SPA origin `http://localhost:5173` to redeem the authorization code.

## 5. React token acquisition in the `local` profile

Keep the access token in memory, as in note 01. Point MSAL at Entra ID in the default profile. In the `local` profile, run Authorization Code + PKCE against `http://localhost:8082`.

### 5.1 `frontend/src/auth/localPkce.ts`

```ts
const asBase = 'http://localhost:8082';
const clientId = 'control-center-registration-ui';
const redirectUri = 'http://localhost:5173';
const scopes = 'openid registration.read';

function randomUrlSafe(bytes = 32): string {
  const buffer = new Uint8Array(bytes);
  crypto.getRandomValues(buffer);
  return btoa(String.fromCharCode(...buffer)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return btoa(String.fromCharCode(...new Uint8Array(digest)))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

export async function beginLocalLogin(): Promise<void> {
  const verifier = randomUrlSafe();
  const state = randomUrlSafe(16);
  sessionStorage.setItem('pkce_verifier', verifier);
  sessionStorage.setItem('oauth_state', state);
  const challenge = await sha256(verifier);
  const url = new URL(`${asBase}/oauth2/authorize`);
  url.searchParams.set('response_type', 'code');
  url.searchParams.set('client_id', clientId);
  url.searchParams.set('redirect_uri', redirectUri);
  url.searchParams.set('scope', scopes);
  url.searchParams.set('state', state);
  url.searchParams.set('code_challenge', challenge);
  url.searchParams.set('code_challenge_method', 'S256');
  window.location.assign(url.toString());
}

export async function finishLocalLogin(): Promise<string | null> {
  const params = new URLSearchParams(window.location.search);
  const code = params.get('code');
  const state = params.get('state');
  if (!code) {
    return null;
  }
  if (state !== sessionStorage.getItem('oauth_state')) {
    throw new Error('OAuth state mismatch');
  }
  const verifier = sessionStorage.getItem('pkce_verifier');
  sessionStorage.removeItem('pkce_verifier');
  sessionStorage.removeItem('oauth_state');
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    code,
    redirect_uri: redirectUri,
    client_id: clientId,
    code_verifier: verifier ?? '',
  });
  const response = await fetch(`${asBase}/oauth2/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });
  if (!response.ok) {
    throw new Error('Token endpoint rejected the authorization code');
  }
  const payload = await response.json() as { access_token: string };
  window.history.replaceState({}, '', '/');
  return payload.access_token;
}
```

PKCE verifier and `state` live in `sessionStorage` only for the redirect round-trip. The access token itself stays in the in-memory variable from `client.ts`.

### 5.2 Call the API from `App.tsx`

```tsx
const callProtectedApiWithToken = async () => {
  try {
    if (import.meta.env.VITE_AUTH_MODE === 'local') {
      const existing = await finishLocalLogin();
      if (!existing) {
        await beginLocalLogin();
        return;
      }
      setAccessToken(existing);
    } else {
      setAccessToken(await acquireApiToken());
    }
    const res = await apiClient.get('/registrations');
    setApiResult(`200 OK (${res.data.protocol}, scopes: ${res.data.scopes})`);
  } catch {
    setApiResult('Token request or API call failed.');
  }
};
```

On SPA startup in `local` mode, call `finishLocalLogin()` once so the redirect back from `/oauth2/authorize` can complete.

Default mode still uses `acquireApiToken()` from `auth/msal.ts`.

## 6. Run order for the `local` profile

1. Start `idp-server` on port `8080`.
2. Start `auth-server` on port `8082`.
3. Start the SP on port `8081` with `--spring.profiles.active=local`.
4. Start the Vite UI on port `5173` with `VITE_AUTH_MODE=local`.
5. Confirm `GET http://localhost:8080/saml2/idp/metadata` returns XML with the IdP certificate.
6. Confirm `GET http://localhost:8082/.well-known/oauth-authorization-server` returns issuer `http://localhost:8082`.

## 7. Verification checklist

1. SP-initiated login reaches the local IdP form and returns to `/login/saml2/sso/azure`.
2. The `SAMLResponse` has `InResponseTo` equal to the `AuthnRequest` ID, audience equal to the SP entity ID, and recipient equal to the ACS.
3. A user who picks `app-admin` receives `FACTOR_SAML_RESPONSE`, `ROLE_USER`, and `ROLE_ADMIN`.
4. A replayed or unsigned `SAMLResponse` is rejected.
5. `POST /logout` produces a signed `LogoutResponse` at `/logout/saml2/slo`.
6. `GET /api/registrations` without a Bearer token returns `401`.
7. Authorization Code + PKCE against port `8082` yields a JWT whose `aud` is `api://control-center-registration` and whose `scp` contains `registration.read`.
8. The same API call with that token returns `200`.
9. A token with the wrong audience or issuer is rejected.
10. Switching back to the default profile restores Entra ID metadata, issuer, and MSAL.
