<#-- Copia de theme/base/login/register.ftl de Keycloak 26.0.8 con tres cambios:
     1. La seccion "socialProviders" (Continuar con Google / Facebook), igual que en login.ftl, para que «Crear
        cuenta» tambien ofrezca las redes sociales habilitadas.
     2. El boton de enviar usa motoriaDoRegisterSubmit, porque doRegister es el enlace «Créela aquí» del ingreso.
     3. La casilla de terminos (registerCommons.termsAcceptance) se dibuja aqui, con los enlaces a los Terminos y a la
        Politica de privacidad del portal dentro de la etiqueta.
     Al subir de version de Keycloak, compare con el register.ftl de la version nueva y vuelva a copiarlo si cambio. -->
<#import "template.ftl" as layout>
<#import "user-profile-commons.ftl" as userProfileCommons>
<#import "register-commons.ftl" as registerCommons>
<@layout.registrationLayout displayMessage=messagesPerField.exists('global') displayRequiredFields=true; section>
    <#if section = "header">
        <#if messageHeader??>
            ${kcSanitize(msg("${messageHeader}"))?no_esc}
        <#else>
            ${msg("registerTitle")}
        </#if>
    <#elseif section = "form">
        <form id="kc-register-form" class="${properties.kcFormClass!}" action="${url.registrationAction}" method="post">

            <@userProfileCommons.userProfileFormFields; callback, attribute>
                <#if callback = "afterField">
                <#-- render password fields just under the username or email (if used as username) -->
                    <#if passwordRequired?? && (attribute.name == 'username' || (attribute.name == 'email' && realm.registrationEmailAsUsername))>
                        <div class="${properties.kcFormGroupClass!}">
                            <div class="${properties.kcLabelWrapperClass!}">
                                <label for="password" class="${properties.kcLabelClass!}">${msg("password")}</label> *
                            </div>
                            <div class="${properties.kcInputWrapperClass!}">
                                <div class="${properties.kcInputGroup!}" dir="ltr">
                                    <input type="password" id="password" class="${properties.kcInputClass!}" name="password"
                                           autocomplete="new-password"
                                           aria-invalid="<#if messagesPerField.existsError('password','password-confirm')>true</#if>"
                                    />
                                    <button class="${properties.kcFormPasswordVisibilityButtonClass!}" type="button" aria-label="${msg('showPassword')}"
                                            aria-controls="password"  data-password-toggle
                                            data-icon-show="${properties.kcFormPasswordVisibilityIconShow!}" data-icon-hide="${properties.kcFormPasswordVisibilityIconHide!}"
                                            data-label-show="${msg('showPassword')}" data-label-hide="${msg('hidePassword')}">
                                        <i class="${properties.kcFormPasswordVisibilityIconShow!}" aria-hidden="true"></i>
                                    </button>
                                </div>

                                <#if messagesPerField.existsError('password')>
                                    <span id="input-error-password" class="${properties.kcInputErrorMessageClass!}" aria-live="polite">
		                                ${kcSanitize(messagesPerField.get('password'))?no_esc}
		                            </span>
                                </#if>
                            </div>
                        </div>

                        <div class="${properties.kcFormGroupClass!}">
                            <div class="${properties.kcLabelWrapperClass!}">
                                <label for="password-confirm"
                                       class="${properties.kcLabelClass!}">${msg("passwordConfirm")}</label> *
                            </div>
                            <div class="${properties.kcInputWrapperClass!}">
                                <div class="${properties.kcInputGroup!}" dir="ltr">
                                    <input type="password" id="password-confirm" class="${properties.kcInputClass!}"
                                           name="password-confirm" autocomplete="new-password"
                                           aria-invalid="<#if messagesPerField.existsError('password-confirm')>true</#if>"
                                    />
                                    <button class="${properties.kcFormPasswordVisibilityButtonClass!}" type="button" aria-label="${msg('showPassword')}"
                                            aria-controls="password-confirm"  data-password-toggle
                                            data-icon-show="${properties.kcFormPasswordVisibilityIconShow!}" data-icon-hide="${properties.kcFormPasswordVisibilityIconHide!}"
                                            data-label-show="${msg('showPassword')}" data-label-hide="${msg('hidePassword')}">
                                        <i class="${properties.kcFormPasswordVisibilityIconShow!}" aria-hidden="true"></i>
                                    </button>
                                </div>

                                <#if messagesPerField.existsError('password-confirm')>
                                    <span id="input-error-password-confirm" class="${properties.kcInputErrorMessageClass!}" aria-live="polite">
		                                ${kcSanitize(messagesPerField.get('password-confirm'))?no_esc}
		                            </span>
                                </#if>
                            </div>
                        </div>
                    </#if>
                </#if>
            </@userProfileCommons.userProfileFormFields>

            <#-- Casilla obligatoria de Términos y Política de privacidad. Aparece cuando el flujo de registro del realm
                 tiene «Terms and conditions» en REQUIRED (Keycloak define termsAcceptanceRequired): el servidor rechaza
                 el registro sin la casilla y, con la acción requerida TERMS_AND_CONDITIONS habilitada, guarda la fecha
                 de aceptación en el atributo terms_and_conditions del usuario. El campo debe llamarse termsAccepted.
                 Los enlaces abren el portal en otra pestaña para no perder lo escrito (MOTORIA_PORTAL_URL). -->
            <#assign motoriaPortalUrl = (properties.motoriaPortalUrl!'')?remove_ending('/')>
            <#if termsAcceptanceRequired??>
                <div class="${properties.kcFormGroupClass!} motoria-terms">
                    <div class="motoria-terms__row">
                        <input type="checkbox" id="termsAccepted" name="termsAccepted" class="motoria-terms__input" required
                               aria-describedby="motoria-terms-hint<#if messagesPerField.existsError('termsAccepted')> input-error-terms-accepted</#if>"
                               aria-invalid="<#if messagesPerField.existsError('termsAccepted')>true</#if>"
                        />
                        <label for="termsAccepted" class="motoria-terms__label">
                            ${msg("motoriaTermsAcceptStart")}
                            <a href="${motoriaPortalUrl}/terminos" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalTerms")}</a>
                            ${msg("motoriaLegalAnd")}
                            <a href="${motoriaPortalUrl}/privacidad" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalPrivacy")}</a>${msg("motoriaTermsAcceptEnd")}
                        </label>
                    </div>
                    <p id="motoria-terms-hint" class="motoria-terms__hint">${msg("motoriaTermsHint")}</p>
                    <#if messagesPerField.existsError('termsAccepted')>
                        <span id="input-error-terms-accepted" class="${properties.kcInputErrorMessageClass!}" aria-live="polite">
                            ${kcSanitize(messagesPerField.get('termsAccepted'))?no_esc}
                        </span>
                    </#if>
                </div>
            <#elseif motoriaPortalUrl?has_content>
                <#-- Realm sin la casilla configurada: queda la nota con los enlaces. -->
                <p id="motoria-legal-note" class="motoria-legal-note">
                    ${msg("motoriaLegalIntro")}
                    <a href="${motoriaPortalUrl}/terminos" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalTerms")}</a>
                    ${msg("motoriaLegalAnd")}
                    <a href="${motoriaPortalUrl}/privacidad" target="_blank" rel="noopener noreferrer">${msg("motoriaLegalPrivacy")}</a>${msg("motoriaLegalEnd")}
                </p>
            </#if>

            <#if recaptchaRequired?? && (recaptchaVisible!false)>
                <div class="form-group">
                    <div class="${properties.kcInputWrapperClass!}">
                        <div class="g-recaptcha" data-size="compact" data-sitekey="${recaptchaSiteKey}" data-action="${recaptchaAction}"></div>
                    </div>
                </div>
            </#if>

            <div class="${properties.kcFormGroupClass!}">
                <div id="kc-form-options" class="${properties.kcFormOptionsClass!}">
                    <div class="${properties.kcFormOptionsWrapperClass!}">
                        <span><a href="${url.loginUrl}">${kcSanitize(msg("backToLogin"))?no_esc}</a></span>
                    </div>
                </div>

                <#if recaptchaRequired?? && !(recaptchaVisible!false)>
                    <script>
                        function onSubmitRecaptcha(token) {
                            document.getElementById("kc-register-form").requestSubmit();
                        }
                    </script>
                    <div id="kc-form-buttons" class="${properties.kcFormButtonsClass!}">
                        <button class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!} g-recaptcha" 
                            data-sitekey="${recaptchaSiteKey}" data-callback='onSubmitRecaptcha' data-action='${recaptchaAction}' type="submit">
                            ${msg("motoriaDoRegisterSubmit")}
                        </button>
                    </div>
                <#else>
                    <div id="kc-form-buttons" class="${properties.kcFormButtonsClass!}">
                        <input class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!}" type="submit" value="${msg("motoriaDoRegisterSubmit")}"/>
                    </div>
                </#if>
            </div>
        </form>
        <script type="module" src="${url.resourcesPath}/js/passwordVisibility.js"></script>
    <#elseif section = "socialProviders" >
        <#if realm.password && social?? && social.providers?has_content>
            <div id="kc-social-providers" class="${properties.kcFormSocialAccountSectionClass!}">
                <hr/>
                <h2>${msg("identity-provider-login-label")}</h2>

                <ul class="${properties.kcFormSocialAccountListClass!} <#if social.providers?size gt 3>${properties.kcFormSocialAccountListGridClass!}</#if>">
                    <#list social.providers as p>
                        <li>
                            <a id="social-${p.alias}" class="${properties.kcFormSocialAccountListButtonClass!} <#if social.providers?size gt 3>${properties.kcFormSocialAccountGridItem!}</#if>"
                                    type="button" href="${p.loginUrl}">
                                <#if p.iconClasses?has_content>
                                    <i class="${properties.kcCommonLogoIdP!} ${p.iconClasses!}" aria-hidden="true"></i>
                                    <span class="${properties.kcFormSocialAccountNameClass!} kc-social-icon-text">${p.displayName!}</span>
                                <#else>
                                    <span class="${properties.kcFormSocialAccountNameClass!}">${p.displayName!}</span>
                                </#if>
                            </a>
                        </li>
                    </#list>
                </ul>
            </div>
        </#if>
    </#if>
</@layout.registrationLayout>
