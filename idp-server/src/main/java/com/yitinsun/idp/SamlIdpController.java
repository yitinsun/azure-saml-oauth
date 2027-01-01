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
import org.opensaml.security.credential.CredentialSupport;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.keyinfo.impl.X509KeyInfoGeneratorFactory;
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
        return ssoPage(SamlCodec.escapeHtml(relayState), SamlCodec.escapeHtml(inResponseTo));
    }

    private String ssoPage(String relayState, String inResponseTo) {
        return """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width, initial-scale=1"/>
              <title>Local SAML IdP</title>
              <style>
                :root {
                  --hypermint: #3effc0;
                  --tempermint: #035c67;
                  --tempermint-dark: #012529;
                  --darkmint: #002f32;
                  --champagne: #edebe7;
                  --white: #ffffff;
                  --button-ink: #00363d;
                }
                * { box-sizing: border-box; }
                html, body { margin: 0; min-height: 100%; }
                body {
                  font-family: Inter, "Segoe UI", sans-serif;
                  background: var(--champagne);
                  color: var(--darkmint);
                  font-size: 16px;
                  min-height: 100vh;
                  display: flex;
                  flex-direction: column;
                }
                .header, .footer {
                  background: var(--tempermint);
                  color: var(--white);
                  padding: 1rem 1.5rem;
                  display: flex;
                  align-items: center;
                  justify-content: space-between;
                  gap: 1rem;
                }
                .wordmark { color: var(--hypermint); font-weight: 600; font-size: 1.25rem; }
                .badge {
                  border: 1px solid var(--hypermint);
                  color: var(--hypermint);
                  border-radius: 999px;
                  padding: 0.25rem 0.75rem;
                  font-size: 0.85rem;
                  font-weight: 500;
                }
                .page { flex: 1; max-width: 32rem; width: 100%; margin: 0 auto; padding: 2.5rem 1.5rem; }
                .card {
                  background: var(--white);
                  border-radius: 8px;
                  padding: 1.75rem;
                  box-shadow: 0 12px 32px rgba(0, 47, 50, 0.08);
                }
                h1 {
                  margin: 0 0 0.5rem;
                  font-size: 28px;
                  font-weight: 600;
                  color: var(--tempermint-dark);
                }
                .tagline { margin: 0 0 1.5rem; font-style: italic; color: var(--darkmint); }
                label { display: block; margin: 0.9rem 0 0.35rem; font-weight: 500; }
                input, select {
                  height: 3rem;
                  width: 100%;
                  border: 1px solid #cfcbc4;
                  border-radius: 8px;
                  padding: 0 0.75rem;
                  font: inherit;
                  background: var(--white);
                  color: var(--darkmint);
                }
                input:focus, select:focus { outline: 2px solid var(--tempermint); }
                button {
                  margin-top: 1.25rem;
                  width: 100%;
                  background: var(--hypermint);
                  color: var(--button-ink);
                  font-weight: 500;
                  border: 0;
                  border-radius: 8px;
                  padding: 16px 32px;
                  cursor: pointer;
                  font-family: inherit;
                  font-size: 1rem;
                }
                .hint { margin: 1rem 0 0; font-size: 0.9rem; color: var(--tempermint); }
                .footer { margin-top: auto; font-size: 0.95rem; }
                @media (prefers-reduced-motion: reduce) {
                  * { transition: none !important; animation: none !important; }
                }
              </style>
            </head>
            <body>
              <header class="header">
                <div class="wordmark">Control Center</div>
                <div class="badge">Local IdP · 8080</div>
              </header>
              <main class="page">
                <section class="card">
                  <h1>Sign in with SAML 2.0</h1>
                  <p class="tagline">Choose a lab identity. The IdP will issue a signed assertion.</p>
                  <form method="post" action="/saml2/idp/issue">
                    <input type="hidden" name="relayState" value="__RELAY_STATE__"/>
                    <input type="hidden" name="inResponseTo" value="__IN_RESPONSE_TO__"/>
                    <label for="username">Username</label>
                    <input id="username" name="username" value="admin@examplecorp.com" autocomplete="username"/>
                    <label for="role">Role</label>
                    <select id="role" name="role">
                      <option value="app-admin">app-admin</option>
                      <option value="app-user">app-user</option>
                    </select>
                    <button type="submit">Issue signed SAMLResponse</button>
                  </form>
                  <p class="hint">app-admin maps to ROLE_ADMIN on the service provider.</p>
                </section>
              </main>
              <footer class="footer">SAML 2.0 local identity provider</footer>
            </body>
            </html>
            """
                .replace("__RELAY_STATE__", relayState)
                .replace("__IN_RESPONSE_TO__", inResponseTo);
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
        BasicX509Credential credential = CredentialSupport.getSimpleCredential(loadCertificate(), loadPrivateKey());
        signature.setSigningCredential(credential);
        signature.setSignatureAlgorithm(SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256);
        signature.setCanonicalizationAlgorithm(SignatureConstants.ALGO_ID_C14N_EXCL_OMIT_COMMENTS);
        X509KeyInfoGeneratorFactory keyInfoFactory = new X509KeyInfoGeneratorFactory();
        keyInfoFactory.setEmitEntityCertificate(true);
        signature.setKeyInfo(keyInfoFactory.newInstance().generate(credential));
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
            <html lang="en">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width, initial-scale=1"/>
              <title>Continuing SAML</title>
              <style>
                body {
                  margin: 0;
                  min-height: 100vh;
                  display: grid;
                  place-items: center;
                  background: #edebe7;
                  color: #002f32;
                  font-family: Inter, "Segoe UI", sans-serif;
                }
                .card {
                  background: #ffffff;
                  border-radius: 8px;
                  padding: 1.75rem;
                  max-width: 28rem;
                  text-align: center;
                }
                h1 { margin: 0 0 0.5rem; font-size: 22px; color: #012529; }
                p { margin: 0; }
                button {
                  margin-top: 1rem;
                  background: #3effc0;
                  color: #00363d;
                  border: 0;
                  border-radius: 8px;
                  padding: 12px 24px;
                  font: inherit;
                  font-weight: 500;
                }
              </style>
            </head>
            <body onload="document.forms[0].submit()">
              <section class="card">
                <h1>Continuing sign-in</h1>
                <p>Returning the signed SAML response to the service provider.</p>
                <form method="post" action="%s">
                  <input type="hidden" name="%s" value="%s"/>
                  <input type="hidden" name="RelayState" value="%s"/>
                  <noscript><button type="submit">Continue</button></noscript>
                </form>
              </section>
            </body>
            </html>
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
