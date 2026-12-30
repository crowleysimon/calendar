package com.crowleysimon.calendar.data

import androidx.annotation.StringRes
import com.crowleysimon.calendar.R

data class OpenSourceLicence(
    val groupPrefix: String,
    @param:StringRes val nameRes: Int,
    @param:StringRes val licenceRes: Int,
)

object Licenses {
    val all: List<OpenSourceLicence> = listOf(
        OpenSourceLicence("com.crowleysimon.family", R.string.licence_family_ui, R.string.licence_apache_2),
        OpenSourceLicence("androidx.", R.string.licence_androidx, R.string.licence_apache_2),
        OpenSourceLicence("com.google.dagger", R.string.licence_dagger_hilt, R.string.licence_apache_2),
        OpenSourceLicence("org.jetbrains.kotlinx", R.string.licence_kotlin, R.string.licence_apache_2),
        OpenSourceLicence("junit", R.string.licence_junit, R.string.licence_epl_1),
        OpenSourceLicence("org.robolectric", R.string.licence_robolectric, R.string.licence_mit),
        OpenSourceLicence("org.rsms.inter", R.string.licence_inter, R.string.licence_ofl_1_1),
    )

    fun isCovered(group: String): Boolean = all.any { group.startsWith(it.groupPrefix) }
}
