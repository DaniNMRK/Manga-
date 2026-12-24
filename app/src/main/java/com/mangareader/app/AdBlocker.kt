package com.mangareader.app


object AdBlocker {
    private val hosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com", "exoclick.com",
        "juicyads.com", "trafficjunky.net", "onclickads.net", "onclkds.com", "adnxs.com",
        "taboola.com", "outbrain.com", "mgid.com", "hilltopads.net", "clickadu.com"
    )

    fun isAd(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return hosts.any { h == it || h.endsWith(".$it") }
    }

    val SCRIPT = """
(function(){
if(window.__mr)return;window.__mr=true;
window.open=function(){return null;};
var sel='ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],iframe[src*="doubleclick"],iframe[src*="googlesyndication"],iframe[src*="exoclick"],iframe[src*="popads"],.adsbygoogle,.ad-banner,.ad-container,.popup-ad';
var s=document.createElement('style');s.textContent=sel+'{display:none!important}';
(document.head||document.documentElement).appendChild(s);
})();
""".trimIndent()
}
