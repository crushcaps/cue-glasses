package com.cueglasses.app.update

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.security.MessageDigest

object ApkVerifier {
    fun verify(context: Context, apk: File, expected: UpdateManifest) {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IllegalStateException("Downloaded file is not a valid app package")
        archive.applicationInfo?.apply {
            sourceDir = apk.absolutePath
            publicSourceDir = apk.absolutePath
        }
        if (archive.packageName != context.packageName || archive.packageName != expected.applicationId) {
            throw IllegalStateException("Downloaded update is not Cue Glasses")
        }
        val archiveVersion = archive.longVersionCode
        if (archiveVersion != expected.versionCode.toLong()) {
            throw IllegalStateException("Downloaded update version does not match the release manifest")
        }
        val installed = context.packageManager.getPackageInfo(context.packageName, flags)
        val installedVersion = installed.longVersionCode
        if (archiveVersion <= installedVersion) {
            throw IllegalStateException("Downloaded update is not newer than this install")
        }
        val installedSigners = signerDigests(installed)
        val archiveSigners = signerDigests(archive)
        if (installedSigners.isEmpty() || archiveSigners.isEmpty() || installedSigners != archiveSigners) {
            throw IllegalStateException("Downloaded update is not signed with this app's key")
        }
    }

    private fun signerDigests(info: android.content.pm.PackageInfo): Set<String> {
        val signatures = info.signingInfo?.apkContentsSigners ?: return emptySet()
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        }.toSet()
    }
}
