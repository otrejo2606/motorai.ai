<#-- Marco de todos los correos HTML. Estilos en línea y sin imágenes: muchos clientes de correo bloquean lo demás.
     Los textos salen de messages/messages_<idioma>.properties. -->
<#macro emailLayout>
<html lang="${(locale.language)!'es'}">
<body style="margin:0;padding:0;background:#f4f1ea;font-family:Arial,Helvetica,sans-serif;color:#17303a;">
    <div style="max-width:560px;margin:0 auto;padding:24px 16px;">
        <div style="font-size:22px;font-weight:bold;color:#0b3b3c;padding:0 0 16px;">motoria</div>
        <div style="background:#ffffff;border-radius:12px;padding:24px;font-size:16px;line-height:1.5;">
            <#nested>
        </div>
        <p style="font-size:12px;line-height:1.5;color:#5b6b70;padding:16px 8px 0;margin:0;">${msg("motoriaEmailFooter")}</p>
    </div>
</body>
</html>
</#macro>
