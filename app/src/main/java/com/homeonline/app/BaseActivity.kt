package com.homeonline.app

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

open class BaseActivity : AppCompatActivity() {
    private val hubListener = Runnable { callUi(); onHubChanged() }
    private var dlg: AlertDialog? = null
    private var dlgKey = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL // هەموو بەرنامەکە کوردی/ڕاستبەچەپ
    }

    override fun onStart() {
        super.onStart()
        Hub.visible++
        Hub.listeners.add(hubListener)
        hubListener.run()
    }

    override fun onStop() {
        super.onStop()
        Hub.listeners.remove(hubListener)
        Hub.visible--
        if (Hub.visible <= 0) { Hub.visible = 0; Hub.unlocked = false }
        dlg?.dismiss(); dlg = null; dlgKey = ""
    }

    open fun onHubChanged() {}

    /** داوای مۆڵەت دەکات. ئەگەر پێشتر دراوە true دەگەڕێنێتەوە. */
    fun need(p: String): Boolean {
        if (ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED) return true
        ActivityCompat.requestPermissions(this, arrayOf(p), 1)
        Toast.makeText(this, "ڕێگەپێدان بدە، پاشان دووبارە هەوڵ بدەوە", Toast.LENGTH_SHORT).show()
        return false
    }

    // ---------- پەیوەندی (دیالۆگ) ----------
    private fun callUi() {
        val inc = Hub.incoming; val cp = Hub.callPeer
        val key = when {
            inc != null -> "in:${inc.id}"
            cp != null -> "call:${cp.id}:${Hub.inCall}"
            else -> ""
        }
        if (key == dlgKey) return
        dlg?.dismiss(); dlg = null; dlgKey = key
        if (key.isEmpty()) return
        val b = AlertDialog.Builder(this).setCancelable(false)
        if (inc != null) {
            b.setTitle("📞 " + inc.name).setMessage("پەیوەندی دەکات...")
                .setPositiveButton("وەڵامدانەوە") { _, _ -> Hub.callAccept() }
                .setNegativeButton("ڕەتکردنەوە") { _, _ -> Hub.callReject() }
        } else {
            b.setTitle("📞 " + cp!!.name).setMessage(if (Hub.inCall) "پەیوەندی کراوە" else "زەنگ لێدەدرێت...")
                .setNegativeButton("کۆتایی") { _, _ -> Hub.endCall(true) }
        }
        dlg = b.show()
    }

    // ---------- بایۆمەتری ----------
    private val authFlags: Int
        get() = if (Build.VERSION.SDK_INT >= 30)
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        else BiometricManager.Authenticators.BIOMETRIC_WEAK

    fun canAuth(): Boolean =
        BiometricManager.from(this).canAuthenticate(authFlags) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(onOk: () -> Unit, onFail: () -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("Home Online")
            .setAllowedAuthenticators(authFlags)
            .apply { if (Build.VERSION.SDK_INT < 30) setNegativeButtonText("پاشگەزبوونەوە") }
            .build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onFail() }
        }).authenticate(info)
    }
}
