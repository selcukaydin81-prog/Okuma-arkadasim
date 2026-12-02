package com.okumaarkadasim

/** Metindeki tek bir kelime ve karakter aralığı. */
data class Word(val text: String, val start: Int, val end: Int)

/** Bir cümle: karakter aralığı + içerdiği kelimelerin indeks aralığı. */
data class Sentence(val cStart: Int, val cEnd: Int, val wStart: Int, val wEnd: Int)

object TextModel {

    private val CLOSERS = "\"'”’»)]….!?"

    /** Metni boşluklara göre kelimelere ayırır, her kelimenin konumunu saklar. */
    fun tokenize(text: String): List<Word> {
        val out = ArrayList<Word>()
        var i = 0
        val n = text.length
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            if (i >= n) break
            val s = i
            while (i < n && !text[i].isWhitespace()) i++
            out.add(Word(text.substring(s, i), s, i))
        }
        return out
    }

    /**
     * Metni cümlelere ayırır. Cümle sonu: . ! ? … : işaretinden sonra boşluk,
     * ya da boş satır (paragraf sonu).
     */
    fun sentences(text: String, words: List<Word>): List<Sentence> {
        val bounds = ArrayList<IntArray>()
        var cs = 0
        var i = 0
        val n = text.length

        while (i < n) {
            val c = text[i]

            if (c == '.' || c == '!' || c == '?' || c == '…' || c == ':') {
                var j = i + 1
                while (j < n && CLOSERS.indexOf(text[j]) >= 0) j++
                if (j >= n || text[j].isWhitespace()) {
                    bounds.add(intArrayOf(cs, j))
                    while (j < n && text[j].isWhitespace()) j++
                    cs = j
                    i = j
                    continue
                }
            }

            if (c == '\n') {
                var k = i + 1
                while (k < n && (text[k] == ' ' || text[k] == '\t' || text[k] == '\r')) k++
                if (k < n && text[k] == '\n') {
                    bounds.add(intArrayOf(cs, i))
                    while (k < n && text[k].isWhitespace()) k++
                    cs = k
                    i = k
                    continue
                }
            }
            i++
        }
        if (cs < n) bounds.add(intArrayOf(cs, n))

        // her sınıra düşen kelimeleri tek geçişte eşle
        val out = ArrayList<Sentence>()
        var w = 0
        for (b in bounds) {
            val s = b[0]
            val e = b[1]
            while (w < words.size && words[w].start < s) w++
            if (w >= words.size || words[w].start >= e) continue
            val first = w
            var last = first
            while (last + 1 < words.size && words[last + 1].start < e) last++
            out.add(Sentence(s, e, first, last))
            w = last + 1
        }
        return out
    }

    /** Verilen karakter konumundaki (ya da ondan hemen önceki) kelimenin indeksi. */
    fun wordIndexAtChar(words: List<Word>, charIndex: Int): Int {
        if (words.isEmpty()) return -1
        var lo = 0
        var hi = words.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (words[mid].start <= charIndex) {
                best = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return if (best < 0) 0 else best
    }

    /** Kelimenin hangi cümlede olduğunu bulur. */
    fun sentenceOfWord(sentences: List<Sentence>, wordIndex: Int): Int {
        for (a in sentences.indices) {
            val s = sentences[a]
            if (wordIndex >= s.wStart && wordIndex <= s.wEnd) return a
        }
        return -1
    }

    /** 3. sınıf seviyesinde örnek hikâye. */
    const val SAMPLE: String =
        "Kayıp Düdük\n\n" +
        "Zeynep o sabah çok mutluydu. Çünkü bugün sınıfın bahçe oyunlarını o yönetecekti. " +
        "Öğretmeni ona parlak, gümüş renkli bir düdük vermişti.\n\n" +
        "Teneffüs zili çaldı. Zeynep cebine davrandı ama düdük yoktu. Cebi bomboştu.\n\n" +
        "\"Eyvah!\" dedi. \"Düdüğü kaybettim.\"\n\n" +
        "Arkadaşı Mert yanına geldi. \"Üzülme,\" dedi. \"Birlikte ararız. Sabah nerelere gittin?\"\n\n" +
        "Zeynep düşündü. Önce sınıfa girmişti. Sonra kütüphaneye uğramıştı. " +
        "En son da su içmek için çeşmeye gitmişti.\n\n" +
        "İkisi önce sınıfa baktılar. Sıraların altı, çantanın içi, hepsi bomboştu. " +
        "Sonra kütüphaneye koştular. Kitapların arasında da yoktu.\n\n" +
        "Tam vazgeçecekken Mert çeşmenin kenarını gösterdi. " +
        "Küçük bir taşın üstünde, güneşte parıldayan bir şey duruyordu.\n\n" +
        "\"Buldum!\" diye bağırdı Mert.\n\n" +
        "Zeynep düdüğü aldı ve gülümsedi. O gün oyunları yönetirken düdüğü boynuna taktı. " +
        "Bir daha asla cebine koymadı.\n\n" +
        "Zeynep o akşam annesine şöyle dedi: \"Bir şeyi kaybedince önce sakin olmak, " +
        "sonra adım adım aramak gerekiyor. Ve iyi bir arkadaş her şeyi kolaylaştırıyor.\""
}
