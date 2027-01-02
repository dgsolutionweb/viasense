package com.scanner.obd.update

import org.json.JSONArray

/** What one version brought, as written in docs/changelog.json and published with every release. */
data class ReleaseNotes(val version: String, val date: String, val title: String, val changes: List<String>)

fun parseChangelog(json: String): List<ReleaseNotes> {
    val releases = JSONArray(json)
    return List(releases.length()) { index ->
        val release = releases.getJSONObject(index)
        val changes = release.getJSONArray("changes")
        ReleaseNotes(
            version = release.getString("version"),
            date = readableDate(release.getString("date")),
            title = release.getString("title"),
            changes = List(changes.length()) { changes.getString(it) },
        )
    }
}

/** "2027-01-02" as people read it here: "02/01/2027". */
fun readableDate(date: String): String = date.split("-").reversed().joinToString("/")

enum class ReleaseMark { NEW, INSTALLED, OLDER }

fun releaseMark(version: String, installed: String): ReleaseMark = when {
    isNewerVersion(version, installed) -> ReleaseMark.NEW
    isNewerVersion(installed, version) -> ReleaseMark.OLDER
    else -> ReleaseMark.INSTALLED
}
