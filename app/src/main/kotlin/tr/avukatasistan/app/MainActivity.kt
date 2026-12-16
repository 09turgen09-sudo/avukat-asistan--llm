package tr.avukatasistan.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tr.avukatasistan.app.ui.AppRoot
import tr.avukatasistan.app.ui.AppViewModel

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ekran görüntüsü, ekran kaydı ve "son uygulamalar" önizlemesi kapalı (müvekkil verisi görünmesin).
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            // Uzun işlerde (özet, dilekçe, belge okuma) ekran açık kalır: ekran kararınca Android uygulamayı
            // yavaşlatıyor (A33 testinde 7 dk'lık özet 11,5 dk'ya çıktı). İş bitince ekran normal kapanır.
            val busy = vm.state.collectAsStateWithLifecycle().value.busy != null
            val view = LocalView.current
            SideEffect { view.keepScreenOn = busy }
            AppRoot(vm)
        }
        // Bilgisayardan deneme için: adb shell am start -n tr.avukatasistan.app/.MainActivity --ez ozTest true
        if (savedInstanceState == null && intent.getBooleanExtra("ozTest", false)) {
            vm.go(tr.avukatasistan.app.ui.Screen.SETTINGS)
            vm.selfTest()
        }
        // Uydurma belgelerle belge testi (dosyalar files/test-corpus/ altına adb ile kopyalanır):
        // adb shell am start -n tr.avukatasistan.app/.MainActivity --ez korpusTest true [--ez model false]
        if (savedInstanceState == null && intent.getBooleanExtra("korpusTest", false)) {
            vm.go(tr.avukatasistan.app.ui.Screen.SETTINGS)
            vm.corpusTest(withModel = intent.getBooleanExtra("model", true))
        }
        // Kendi Yargı kaynaklı sohbet kalite testi (senaryolar files/sohbet-testi.txt, bkz. AppViewModel.sohbetTesti):
        // adb shell am start -n tr.avukatasistan.app/.MainActivity --ez sohbetTesti true
        if (savedInstanceState == null && intent.getBooleanExtra("sohbetTesti", false)) {
            vm.go(tr.avukatasistan.app.ui.Screen.CHAT)
            vm.sohbetTesti()
        }
    }
}
