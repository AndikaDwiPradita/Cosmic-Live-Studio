package com.cosmic.livestudio

import android.os.Bundle
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var ipInput: EditText
    private lateinit var pairingPortInput: EditText
    private lateinit var pairingCodeInput: EditText
    private lateinit var connectPortInput: EditText
    private lateinit var connectButton: Button
    private lateinit var mirrorTextureView: TextureView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(android.graphics.Color.BLACK)

        // IP Address
        val ipLabel = TextView(this)
        ipLabel.text = "HP 1 IP Address:"
        ipLabel.setTextColor(android.graphics.Color.WHITE)
        ipLabel.textSize = 14f

        ipInput = EditText(this)
        ipInput.setText("192.168.43.1")
        ipInput.setTextColor(android.graphics.Color.WHITE)
        ipInput.textSize = 14f
        ipInput.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        // Pairing Port
        val pairingPortLabel = TextView(this)
        pairingPortLabel.text = "Pairing Port:"
        pairingPortLabel.setTextColor(android.graphics.Color.WHITE)
        pairingPortLabel.textSize = 14f

        pairingPortInput = EditText(this)
        pairingPortInput.setText("37842")
        pairingPortInput.setTextColor(android.graphics.Color.WHITE)
        pairingPortInput.textSize = 14f

        // Pairing Code
        val pairingCodeLabel = TextView(this)
        pairingCodeLabel.text = "Pairing Code:"
        pairingCodeLabel.setTextColor(android.graphics.Color.WHITE)
        pairingCodeLabel.textSize = 14f

        pairingCodeInput = EditText(this)
        pairingCodeInput.setText("482915")
        pairingCodeInput.setTextColor(android.graphics.Color.WHITE)
        pairingCodeInput.textSize = 14f

        // Connect Port
        val connectPortLabel = TextView(this)
        connectPortLabel.text = "Connect Port:"
        connectPortLabel.setTextColor(android.graphics.Color.WHITE)
        connectPortLabel.textSize = 14f

        connectPortInput = EditText(this)
        connectPortInput.setText("41295")
        connectPortInput.setTextColor(android.graphics.Color.WHITE)
        connectPortInput.textSize = 14f

        // Connect button
        connectButton = Button(this)
        connectButton.text = "PUSH SERVER & START MIRROR"
        connectButton.setTextColor(android.graphics.Color.BLACK)
        connectButton.textSize = 12f

        // Mirror texture view
        mirrorTextureView = TextureView(this)
        mirrorTextureView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        // Add views to root
        root.addView(ipLabel)
        root.addView(ipInput)
        root.addView(pairingPortLabel)
        root.addView(pairingPortInput)
        root.addView(pairingCodeLabel)
        root.addView(pairingCodeInput)
        root.addView(connectPortLabel)
        root.addView(connectPortInput)
        root.addView(connectButton)
        root.addView(mirrorTextureView)

        setContentView(root)
    }
}
