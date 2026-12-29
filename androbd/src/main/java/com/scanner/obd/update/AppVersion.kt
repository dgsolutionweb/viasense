package com.scanner.obd.update

private val VERSION = Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)(?:-beta\.(\d+))?$""")

private fun parts(version: String): List<Int>? = VERSION.find(version)?.groupValues?.drop(1)?.map {
    // no beta number: the final version, which comes after all its betas
    if (it.isEmpty()) Int.MAX_VALUE else it.toIntOrNull() ?: return null
}

/** Whether [candidate] should replace [installed]; anything unreadable never does. */
fun isNewerVersion(candidate: String, installed: String): Boolean {
    val new = parts(candidate) ?: return false
    val old = parts(installed) ?: return false
    return new.zip(old).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}

/** "v3.0.2-beta.3" as people read it: "3.0.2 beta 3". */
fun readableVersion(version: String): String = version.trimStart('v', 'V').replace("-beta.", " beta ")

/** The release tag in ".../releases/tag/v3.0.2-beta.3", where GitHub sends "latest". */
fun tagFromReleaseUrl(url: String?): String? =
    url?.substringAfter("/releases/tag/", "")?.takeIf { VERSION.matches(it) }
