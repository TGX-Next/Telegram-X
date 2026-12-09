package tgx.webproxy

/** A risk of web proxies on this phone, told before one is saved */
class WebProxyRisk(
  val kind: Kind,
  val isRemovedByUpdate: Boolean,
  val absentFromAndroid: String
) {
  enum class Kind {
    RENDERER_IN_APP,
    SHARED_PROFILE,
    LATE_HARDENING,
    BRIDGE_IN_FRAMES
  }
}

object WebProxyRisks {
  @JvmStatic
  fun of(capabilities: WebViewCapabilities): List<WebProxyRisk> {
    val risks = ArrayList<WebProxyRisk>()
    if (!capabilities.isRendererApart) {
      risks += WebProxyRisk(WebProxyRisk.Kind.RENDERER_IN_APP, true, "11")
    }
    if (!capabilities.hasProfiles) {
      risks += WebProxyRisk(WebProxyRisk.Kind.SHARED_PROFILE, true, "11")
    }
    if (!capabilities.hasDocumentStartScript) {
      risks += WebProxyRisk(WebProxyRisk.Kind.LATE_HARDENING, true, "6.0")
    }
    if (!capabilities.hasWebMessageListener) {
      risks += WebProxyRisk(WebProxyRisk.Kind.BRIDGE_IN_FRAMES, true, "5.0")
    }
    return risks
  }
}
