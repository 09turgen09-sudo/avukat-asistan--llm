package tr.avukatasistan.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import tr.avukatasistan.app.ui.AppRoot
import tr.avukatasistan.app.ui.AppViewModel

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ekran görüntüsü, ekran kaydı ve "son uygulamalar" önizlemesi kapalı (müvekkil verisi görünmesin).
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent { AppRoot(vm) }
        // Bilgisayardan deneme için: adb shell am start -n tr.avukatasistan.app/.MainActivity --ez ozTest true
        if (savedInstanceState == null && intent.getBooleanExtra("ozTest", false)) {
            vm.go(tr.avukatasistan.app.ui.Screen.SETTINGS)
            vm.selfTest()
        }
    }
}
