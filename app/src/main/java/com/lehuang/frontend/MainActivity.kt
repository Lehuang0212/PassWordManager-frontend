package com.lehuang.frontend

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.lehuang.frontend.ui.AppViewModel
import com.lehuang.frontend.ui.BiometricCoordinator
import com.lehuang.frontend.ui.PasswordManagerApp
import com.lehuang.frontend.ui.theme.FrontendTheme

class MainActivity : FragmentActivity() {
    private val viewModel: AppViewModel by viewModels {
        AppViewModel.Factory((application as PasswordManagerApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val biometric = BiometricCoordinator(this)
        setContent {
            FrontendTheme {
                PasswordManagerApp(viewModel, biometric)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.lock()
    }
}
