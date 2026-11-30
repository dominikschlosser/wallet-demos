<#import "template.ftl" as layout>
<@layout.registrationLayout displayInfo=true; section>
    <#if section = "header">
        ${msg(loginMethodTitle)}
    <#elseif section = "form">
        <form id="kc-login-method-form" action="${url.loginAction}" method="post">
            <#list loginMethods as method>
                <div class="${properties.kcFormGroupClass!}">
                    <button type="submit" name="method" value="${method}"
                            class="${properties.kcButtonClass!} <#if method?is_first>${properties.kcButtonPrimaryClass!}<#else>${properties.kcButtonSecondaryClass!}</#if> ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!}">
                        ${msg("loginMethod." + method, identityProviderName!"")}
                    </button>
                </div>
            </#list>
        </form>
    <#elseif section = "info">
        ${msg(loginMethodInfo)}
    </#if>
</@layout.registrationLayout>
