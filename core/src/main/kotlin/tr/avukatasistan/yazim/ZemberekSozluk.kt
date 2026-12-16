package tr.avukatasistan.yazim

import zemberek.morphology.TurkishMorphology
import zemberek.normalization.TurkishSpellChecker

/**
 * Zemberek ile Türkçe sözlük + biçimbilim denetimi (Apache 2.0, internetsiz). Yüklemesi ~1 sn ve ~150 MB bellek
 * sürdüğü için yalnızca yazım denetimi istendiğinde oluşturulmalı ve iş bitince bırakılmalıdır.
 */
class ZemberekSozluk : Sozluk {
    private val denetci: TurkishSpellChecker = TurkishSpellChecker(TurkishMorphology.builder().setLexicon(zemberek.morphology.lexicon.RootLexicon.getDefault()).disableCache().build())

    override fun dogru(kelime: String): Boolean = runCatching { denetci.check(kelime) }.getOrDefault(true)

    override fun oneriler(kelime: String): List<String> = runCatching { denetci.suggestForWord(kelime) }.getOrDefault(emptyList())
}
