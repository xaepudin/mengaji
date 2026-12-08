package com.quran.labs.androidquran.ui.helpers

import com.quran.data.model.selection.SelectionIndicator
import com.quran.labs.androidquran.data.HafizPageAction
import com.quran.labs.androidquran.common.QuranAyahInfo
import com.quran.labs.androidquran.view.HafizPageProgress
import com.quran.mobile.translation.model.LocalTranslation

interface AyahTracker {
  fun getToolBarPosition(sura: Int, ayah: Int): SelectionIndicator
  fun getQuranAyahInfo(sura: Int, ayah: Int): QuranAyahInfo?
  fun getLocalTranslations(): Array<LocalTranslation>?
  fun applyHafizPageAction(page: Int, action: HafizPageAction)
  fun getHafizProgress(page: Int): HafizPageProgress? = null
  fun setOnHafizProgressChangedListener(page: Int, listener: ((HafizPageProgress) -> Unit)?) = Unit
}
