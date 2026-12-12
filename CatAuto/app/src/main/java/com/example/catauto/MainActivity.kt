package com.example.catauto

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = 40
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, 24, 0, 4) }
        fun field(v: String, number: Boolean) = EditText(this).apply {
            setText(v)
            if (number) inputType = InputType.TYPE_CLASS_NUMBER
        }

        root.addView(TextView(this).apply {
            text = "Cat Auto – tự chơi The Battle Cats\n\n" +
                "1) Bấm \"Mở Trợ năng\" và bật dịch vụ Cat Auto.\n" +
                "2) Mở game (chế độ ngang), vào một màn chơi.\n" +
                "3) Dùng nút 🎯 nổi ở mép trái để hiệu chuẩn 6 điểm.\n" +
                "4) Bấm ▶ để chạy, ⏸ để dừng.\n\nChế độ thông minh: ● = sẵn sàng, ○ = chưa. Hàng 1-2 là 10 ô mèo; 💥 súng, 👷 Mèo Thợ; 👁 = đang đọc màn hình, ⏱ = chạm theo giờ."
            textSize = 15f
        })

        root.addView(Button(this).apply {
            text = "Mở Trợ năng (Accessibility)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Thông tin ứng dụng (Android 13+: bật \"Cho phép cài đặt bị hạn chế\")"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            }
        })

        root.addView(label("Bắn súng thần công mỗi N giây (0 = tắt)"))
        val cannon = field(Cfg.cannonSec(this).toString(), true); root.addView(cannon)
        root.addView(label("Nâng cấp Mèo Thợ mỗi N giây (0 = tắt)"))
        val worker = field(Cfg.workerSec(this).toString(), true); root.addView(worker)
        root.addView(label("Độ trễ giữa các lần chạm (ms, tối thiểu 20)"))
        val gap = field(Cfg.gapMs(this).toString(), true); root.addView(gap)
        root.addView(label("Thứ tự ưu tiên ô mèo (1-10, ngăn cách bằng dấu phẩy)"))
        val order = field(Cfg.orderStr(this), false); root.addView(order)

        root.addView(label("Độ nhạy nhận diện \"sẵn sàng\" (50-99, mặc định 85; thấp = dễ coi là sẵn sàng)"))
        val sens = field(Cfg.sens(this).toString(), true); root.addView(sens)
        val smart = CheckBox(this).apply {
            text = "Chế độ thông minh: đọc màn hình (cần Android 11+)"
            isChecked = Cfg.smart(this@MainActivity)
        }
        root.addView(smart)

        root.addView(Button(this).apply {
            text = "Lưu cài đặt"
            setOnClickListener {
                Cfg.saveSettings(
                    this@MainActivity,
                    cannon.text.toString().toIntOrNull() ?: 15,
                    worker.text.toString().toIntOrNull() ?: 5,
                    gap.text.toString().toIntOrNull() ?: 60,
                    order.text.toString(),
                    smart.isChecked,
                    sens.text.toString().toIntOrNull() ?: 85
                )
                Toast.makeText(this@MainActivity, "Đã lưu", Toast.LENGTH_SHORT).show()
            }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }
}
