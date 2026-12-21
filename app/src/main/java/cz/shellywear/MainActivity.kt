package cz.shellywear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import cz.shellywear.ui.AppRoot
import cz.shellywear.ui.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot(vm) }

        // Dokud je aplikace na displeji, pravidelně obnovujeme stav zařízení.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { vm.pollLoop() }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as ShellyWearApp).wifi.acquire()
    }

    override fun onStop() {
        (application as ShellyWearApp).wifi.release()
        super.onStop()
    }
}
