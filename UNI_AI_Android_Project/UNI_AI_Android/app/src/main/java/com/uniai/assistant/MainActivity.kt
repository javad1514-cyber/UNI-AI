package com.uniai.assistant

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MainActivity : FragmentActivity() {
    private val client = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS).build()
    private val messages = JSONArray()
    private lateinit var log: TextView
    private lateinit var endpoint: EditText
    private lateinit var apiKey: EditText
    private lateinit var model: EditText
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var eyeColor: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showLockScreen()
    }

    private fun showLockScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
        }
        layout.addView(TextView(this).apply {
            text = "UNI AI\nدستیار هوشمند شخصی"
            textSize = 26f; gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "\nبرای ورود، اثر انگشت یا قفل بیومتریک گوشی را تأیید کنید."
            textSize = 16f; gravity = Gravity.CENTER
        })
        val unlock = Button(this).apply { text = "ورود با اثر انگشت" }
        layout.addView(unlock)
        setContentView(layout)
        unlock.setOnClickListener { authenticate() }
        authenticate()
    }

    private fun authenticate() {
        val manager = BiometricManager.from(this)
        val status = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "ابتدا قفل صفحه یا اثر انگشت را در تنظیمات گوشی فعال کنید.", Toast.LENGTH_LONG).show()
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    runOnUiThread { showAssistant() }
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Toast.makeText(this@MainActivity, "ورود انجام نشد: $errString", Toast.LENGTH_LONG).show()
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("ورود امن به UNI AI")
            .setSubtitle("اثر انگشت یا روش امن ثبت‌شده روی گوشی")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    private fun showAssistant() {
        val outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16,16,16,16) }
        outer.addView(TextView(this).apply { text = "UNI AI"; textSize = 25f; gravity = Gravity.CENTER })
        outer.addView(TextView(this).apply {
            text = "برای استفاده از هوش مصنوعی، نشانی یک API سازگار و کلید خودت را وارد کن. کلید فقط در حافظه همین نشست نگه داشته می‌شود."
            textSize = 13f
        })
        endpoint = field("نشانی API (مثلاً https://.../v1/chat/completions)")
        apiKey = field("کلید API")
        apiKey.inputType = 129
        model = field("نام مدل (مثلاً مدل ارائه‌دهنده شما)")
        outer.addView(endpoint); outer.addView(apiKey); outer.addView(model)

        eyeColor = Spinner(this)
        eyeColor.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("رنگ چشم: انتخاب نشده", "قهوه‌ای", "آبی", "سبز", "عسلی", "خاکستری", "رنگ دیگر"))
        outer.addView(eyeColor)
        outer.addView(TextView(this).apply {
            text = "رنگ چشم فقط یک مشخصه نمایشی پروفایل است و برای احراز هویت استفاده نمی‌شود. تشخیص رنگ چشم با دوربین جایگزین تشخیص عنبیه یا اثر انگشت نیست."
            textSize = 12f
        })

        log = TextView(this).apply { text = "سلام! من UNI AI هستم. برای شروع، اتصال API را تنظیم کن."; textSize = 15f }
        val scroll = ScrollView(this)
        scroll.addView(log)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        input = EditText(this).apply { hint = "دستور خود را فارسی بنویس..." }
        outer.addView(input)
        send = Button(this).apply { text = "ارسال دستور" }
        outer.addView(send)
        send.setOnClickListener { sendMessage() }
        val lock = Button(this).apply { text = "قفل کردن برنامه" }
        outer.addView(lock)
        lock.setOnClickListener { showLockScreen() }
        setContentView(outer)
    }

    private fun field(hintText: String): EditText = EditText(this).apply { hint = hintText }

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty()) return
        val url = endpoint.text.toString().trim()
        val key = apiKey.text.toString().trim()
        val modelName = model.text.toString().trim()
        if (!url.startsWith("https://") || key.isEmpty() || modelName.isEmpty()) {
            Toast.makeText(this, "نشانی HTTPS، کلید API و نام مدل را کامل کن.", Toast.LENGTH_LONG).show()
            return
        }
        input.setText("")
        send.isEnabled = false
        log.append("\n\nشما: $prompt\nUNI AI: در حال پاسخ‌گویی...")
        messages.put(JSONObject().put("role", "user").put("content", prompt))
        val body = JSONObject().put("model", modelName).put("messages", messages)
            .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url(url).header("Authorization", "Bearer $key")
            .post(body).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { send.isEnabled = true; log.append("\nخطای اتصال: ${e.message}") }
            }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val raw = it.body?.string().orEmpty()
                    val answer = try {
                        JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                            .getJSONObject("message").getString("content")
                    } catch (_: Exception) { "پاسخ قابل‌خواندن نبود. وضعیت سرور: ${it.code}\n$raw" }
                    if (it.isSuccessful) messages.put(JSONObject().put("role", "assistant").put("content", answer))
                    runOnUiThread { send.isEnabled = true; log.append("\n$answer") }
                }
            }
        })
    }
}
