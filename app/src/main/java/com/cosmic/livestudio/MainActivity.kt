package com.cosmic.livestudio

import android.app.Activity
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: LinearLayout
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
        root.backgroundColor = android.graphics.Color.BLACK

        // IP Address
        val ipLabel = TextView(this)
        ipLabel.text = "HP 1 IP Address:"
        ipLabel.textColor = android.graphics.Color.WHITE
        ipLabel.textSize = 14f

        ipInput = EditText(this)
        ipInput.text = "192.168.43.1"
        ipInput.textColor = android.graphics.Color.WHITE
        ipInput.textSize = 14f
        ipInput.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        // Pairing Port
        val pairingPortLabel = TextView(this)
        pairingPortLabel.text = "Pairing Port:"
        pairingPortLabel.textColor = android.graphics.Color.WHITE
        pairingPortLabel.textSize = 14f

        pairingPortInput = EditText(this)
        pairingPortInput.text = "37842"
        pairingPortInput.textColor = android.graphics.Color.WHITE
        pairingPortInput.textSize = 14f

        // Pairing Code
        val pairingCodeLabel = TextView(this)
        pairingCodeLabel.text = "Pairing Code:"
        pairingCodeLabel.textColor = android.graphics.Color.WHITE
        pairingCodeLabel.textSize = 14f

        pairingCodeInput = EditText(this)
        pairingCodeInput.text = "482915"
        pairingCodeInput.textColor = android.graphics.Color.WHITE
        pairingCodeInput.textSize = 14f

        // Connect Port
        val connectPortLabel = TextView(this)
        connectPortLabel.text = "Connect Port:"
        connectPortLabel.textColor = android.graphics.Color.WHITE
        connectPortLabel.textSize = 14f

        connectPortInput = EditText(this)
        connectPortInput.text = "41295"
        connectPortInput.textColor = android.graphics.Color.WHITE
        connectPortInput.textSize = 14f

        // Connect button
        connectButton = Button(this)
        connectButton.text = "PUSH SERVER & START MIRROR"
        connectButton.textColor = android.graphics.Color.BLACK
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
