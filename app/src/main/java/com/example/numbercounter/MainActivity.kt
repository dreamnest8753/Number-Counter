package com.example.numbercounter

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        root.addView(TextView(this).apply {
            textSize = 18f
            text = "সংখ্যা গণক\n\n১) নিচের বাটনে চাপুন\n২) 'Installed apps / Downloaded apps' থেকে \"সংখ্যা গণক\" বেছে চালু করুন\n৩) এরপর যেকোনো স্ক্রিনে ভাসমান প্যানেল দেখা যাবে (টেনে সরানো যায়)"
        })
        root.addView(Button(this).apply {
            text = "Accessibility সেটিংস খুলুন"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        setContentView(root)
    }
}
