<#-- Acción requerida «Terms and Conditions» de Keycloak (TERMS_AND_CONDITIONS): la ve quien entra por primera vez sin
     haber pasado por el formulario de registro (Google o Facebook, o una cuenta creada por un administrador) y quien
     tenga la acción pendiente. Copia de theme/base/login/terms.ftl de Keycloak 26.0.8 con el texto y los enlaces de
     Motoria. Los botones deben llamarse accept y cancel. -->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false; section>
    <#if section = "header">
        ${msg("termsTitle")}
    <#elseif section = "form">
    <#assign motoriaPortalUrl = (properties.motoriaPortalUrl!'')?remove_ending('/')>
    <div id="kc-terms-text" class="motoria-terms-page">
        <p>
            ${msg("motoriaTermsPageIntro")}
            <a href="${motoriaPortalUrl}/terminos" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalTerms")}</a>
            ${msg("motoriaLegalAnd")}
            <a href="${motoriaPortalUrl}/privacidad" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalPrivacy")}</a>${msg("motoriaLegalEnd")}
        </p>
        <p>${msg("motoriaTermsHint")}</p>
        <p>${msg("motoriaTermsPageDecline")}</p>
    </div>
    <form class="form-actions" action="${url.loginAction}" method="POST">
        <input class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonLargeClass!}" name="accept" id="kc-accept" type="submit" value="${msg("doAccept")}"/>
        <input class="${properties.kcButtonClass!} ${properties.kcButtonDefaultClass!} ${properties.kcButtonLargeClass!}" name="cancel" id="kc-decline" type="submit" value="${msg("doDecline")}"/>
    </form>
    <div class="clearfix"></div>
    </#if>
</@layout.registrationLayout>
