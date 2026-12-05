package jp.noyaku.app.ui

import android.net.Uri
import android.view.ViewGroup
import android.widget.ScrollView
import jp.noyaku.app.core.AppRow

/** リリース版: 何もしない（デバッグ用の導線は src/debug にだけある）。 */
object DevTools {
    @Suppress("UNUSED_PARAMETER") fun onHomeCreated(a: HomeActivity) {}
    @Suppress("UNUSED_PARAMETER") fun onMainCreated(a: MainActivity, rows: () -> List<AppRow>) {}
    @Suppress("UNUSED_PARAMETER") fun onMainResults(a: MainActivity, rows: List<jp.noyaku.app.core.AppRow>, crop: String?) {}
    @Suppress("UNUSED_PARAMETER") fun onHierarchyRendered(a: HierarchyActivity, content: ViewGroup, scroll: ScrollView) {}
    @Suppress("UNUSED_PARAMETER") fun onGuideCreated(a: GuideActivity) {}
    @Suppress("UNUSED_PARAMETER") fun onDataCreated(a: DataActivity, run: (List<Uri>, String) -> Unit) {}
}
