package com.sumizuri.app.data.translate.words

// The most letters a sound has, written in the sound letters of Japanese or in Chinese characters.
private const val SoundLetters = 8
private const val SoundCharacters = 2
private const val SoundKorean = 4

// Sounds people make, such as gasps, laughs and groans, with the sounds English comics write for them. A translate service takes many of them for words, such as picture, teeth, cormorant or mosquito.
private val Sounds: Map<String, String> = buildMap {
    fun add(english: String, sounds: String) = sounds.split(" ").forEach { put(it, english) }

    // Japanese. Katakana is looked up as hiragana, and a small letter at the end is left off first.
    add("Huh", "え えー えええ は はあ？ へ へえ へー ほえ ほへ ふえ ん？ んん？ あれ ありゃ おや おろ")
    add("Ah", "あ ああ あー い いい！ は！ はあ！ あら")
    add("Ahh", "あああ あうう ああー")
    add("Oh", "お おー ほう ほお ほー おっと")
    add("Whoa", "おお おおお うお うおお うおー うわ うわわ わ わわ わわわ どわ のわ ぬお")
    add("Wow", "わあ わー")
    add("Waah", "うわあ うわー うわああ うええ うえーん うええん うわーん あーん びええ ひええ")
    add("Ugh", "う うう ううう うー うぐ うぐぐ うげ うえ ぐう うぷ おえ おええ")
    add("Ngh", "く くう ぐ ぐぐ ぐぐぐ ぬ ぬう んぐ んぐぐ ふぐ むぐ つ")
    add("Grr", "ぐぬぬ ぐるる ぬぬ ぬぬぬ きー むきー")
    add("Gah", "が があ ぐは ぐあ ぐああ ぐわ ぐわあ ぐお ぐおお がは ごは かは ぐふ げふ ぶは ぶ ぐえ ぐえー ぐほ ごふ")
    add("Aagh", "ぎゃ ぎゃあ ぎゃー ぎゃああ ぎえ ぎええ うぎゃ うぎゃあ うぎゃー のわあ ぬわあ")
    add("Eek", "ひ ひい ひー ひゃ ひゃあ ひゃー ひえ ひゅ きゃ きゃあ きゃー きゃああ いやあ！ ぴ ぴえ")
    add("Ack", "げ げえ ぎく")
    add("Hmph", "ふん ふーん！ む むう むー ぷい")
    add("Hmm", "ん んん んー んんん ふむ ふむふむ ふーん うーん ううん？ うむむ むむ むむむ ふうん")
    add("Mm", "うむ んむ")
    add("Yeah", "うん")
    add("Yeah, yeah", "うんうん")
    add("Heh", "ふ ふふん へ！ くす くすくす ぷぷ")
    add("Hehe", "ふふ ふふふ うふ うふふ へへ へへへ えへ えへへ てへ でへへ ひひ ひひひ いひひ にひひ くくく くく くっくっく")
    add("Haha", "はは ははは あは あはは わはは がはは だはは なはは かかか くはは ふはは ふははは ほほほ おほほ")
    add("Haah", "はあ はー はああ はあはあ ふあ ふああ ふわあ ふわ ぜえ ぜえぜえ ぜえはあ")
    add("Phew", "ふう ふー ほ")
    add("Tch", "ち ちい ちぇ け けえ")
    add("Pfft", "ぷ ぷは ぷはは ぶふ ぷくく")
    add("Cough", "ごほ ごほごほ げほ げほげほ けほ けほけほ こほ こほん ごほん えほん")
    add("Sniff", "ぐす ぐすん ぐすぐす ずず すん くすん すんすん")
    add("Sob", "ひく ひっく しくしく うええん")
    add("Gulp", "ごく ごくり ごくん")
    add("Shh", "し しー しい")
    add("Achoo", "くしゅ くしゅん はくしょん へくし")
    add("Um", "あの あのー えと えーと ええと えっと あのう")
    add("Wh", "な")
    add("Wha", "なあ！ なな なななな ななな")

    // Korean.
    add("Huh", "어 엥 에 엑 엣 엇 어라 어? 응? 에엑 에에 엉 잉 허")
    add("Uh", "어어 어음 저 저기 에또")
    add("Ah", "아 앗 아아 악?")
    add("Oh", "오 오오 오호")
    add("Wow", "와 우와 와아 우와아")
    add("Whoa", "헐 워 우왓 으앗 으아 우앗")
    add("Gasp", "헉 허억 흡 흐읍 헙 히끅")
    add("Haah", "하아 하 하악 허억허억 헉헉 하아하아")
    add("Phew", "휴 휴우 후 후우 후아")
    add("Hmph", "흥 치 피")
    add("Hmm", "흠 흐음 음 으음 흠흠 으으음")
    add("Ugh", "으 윽 으윽 으으 우웩 우욱 욱 웩")
    add("Ngh", "큭 크윽 큿 끄응 끙 크으 읏 흣 으읏 읍")
    add("Grr", "으르렁 크르르 크르릉 으득")
    add("Aagh", "악 아악 으악 으아악 크악 크아악 끄악 끄아악 커헉 컥 쿨럭!")
    add("Eek", "꺄 꺅 꺄악 꺄아악 히익 힉 히이익")
    add("Tch", "쳇 칫 췟 쯧 쯧쯧")
    add("Heh", "훗 흐 픽 피식")
    add("Hehe", "헤헤 히히 후후 흐흐 흐흐흐 후후후 히히히 헤헤헤 에헤헤 킥킥 크크 크크크 ㅎㅎ ㅎㅎㅎ 킬킬")
    add("Haha", "하하 하하하 허허 허허허 푸하하 크하하 아하하 ㅋㅋ ㅋㅋㅋ 으하하 깔깔")
    add("Pfft", "풉 푸흡 풋 푸하")
    add("Cough", "콜록 콜록콜록 쿨럭 쿨럭쿨럭 켁 켁켁 큼 큼큼 크흠 흠칫")
    add("Sniff", "훌쩍 킁 킁킁")
    add("Sob", "흑 흑흑 흐윽 흐흑 흐흐흑 으흑")
    add("Waah", "으앙 우앙 으아앙 엉엉 흐아앙")
    add("Shh", "쉿 쉬")
    add("Gulp", "꿀꺽 꼴깍")
    add("Achoo", "에취 엣취")

    // Chinese.
    add("Ah", "啊 呀 哎呀 啊啊 阿")
    add("Aagh", "啊啊啊 啊啊啊啊 呃啊 哇啊")
    add("Oh", "哦 噢 喔 哦哦")
    add("Huh", "咦 诶 誒 欸 哎 哈? 啊? 嗯? 哦?")
    add("Mm", "嗯 嗯嗯 唔")
    add("Uh", "呃 额 額 呃呃")
    add("Sigh", "唉 哎哎 唉唉")
    add("Hey", "嘿 喂 喂喂 嗨")
    add("Wow", "哇 哇哦 哇塞 哇噻 呜哇 嗚哇 哇哇")
    add("Hmph", "哼 哼哼")
    add("Tch", "切 嘁 啧 嘖 啧啧 嘖嘖")
    add("Ssk", "嘶 咝")
    add("Heh", "呵 呵呵 哈")
    add("Haha", "哈哈 哈哈哈 哈哈哈哈 啊哈哈")
    add("Hehe", "嘿嘿 嘻嘻 嘿嘿嘿 嘻嘻嘻 呵呵呵 桀桀")
    add("Pfft", "噗 噗嗤 噗哈")
    add("Cough", "咳 咳咳 咳咳咳")
    add("Sob", "呜 嗚 呜呜 嗚嗚 呜呜呜 嗚嗚嗚")
    add("Shh", "嘘 噓")
    add("Ow", "哎哟 哎喲 嗷 哎呦")
    add("Ngh", "呜呃 唔唔 呃唔")
}

// What a lone letter is written as when it is no sound of its own but the start of a word that was never finished.
private const val LoneLetters =
    "かka きki くku けke こko さsa しshi すsu せse そso たta ちchi つtsu てte とto なna にni ぬnu ねne のno はha ひhi ふfu へhe ほho まma みmi むmu めme もmo やya ゆyu よyo らra りri るru れre ろro わwa をo がga ぎgi ぐgu げge ごgo ざza じji ずzu ぜze ぞzo だda でde どdo ばba びbi ぶbu べbe ぼbo ぱpa ぴpi ぷpu ぺpe ぽpo"

private val Lone = LoneLetters.split(" ").associate { it.first().toString() to it.drop(1) }

private const val SmallVowels = "ぁぃぅぇぉ"
private const val Vowels = "あいうえお"
private const val LongMarks = "ーｰ〜～~"

// The signs between sounds as English writes them.
private val Signs = mapOf('、' to ", ", '，' to ", ", '。' to ".", '！' to "!", '？' to "?", '　' to " ")

private fun Char.soundsOut() = isLetter() || this in LongMarks

// The English for a text made of nothing but sounds and signs, or null when it says anything more.
internal fun soundsIn(text: String): String? {
    val out = StringBuilder()
    var at = 0
    while (at < text.length) {
        if (!text[at].soundsOut()) {
            out.append(Signs[text[at]] ?: text[at].toString())
            at++
            continue
        }
        var end = at
        while (end < text.length && text[end].soundsOut()) end++
        // Dots may stand before the small letter that ends a sound short, which says nothing more.
        val sound = text.substring(at, end)
        val after = text.drop(end).firstOrNull { it in "?？!！" }
        if (sound !in EndedShort || at == 0) {
            val word = english(sound, after) ?: return null
            out.append(if (out.endsWith(", ")) word.lowercase() else word)
        }
        at = end
    }
    return out.toString().trim().takeIf { answer -> answer.any { it.isLetter() } }
}

private val EndedShort = setOf("っ", "ッ", "ｯ")

private fun english(sound: String, after: Char?): String? {
    val plain = sound
        .map { letter ->
            when (letter) {
                in 'ァ'..'ヶ' -> letter - 0x60
                in LongMarks -> 'ー'
                else -> letter
            }
        }.joinToString("")
        .trimEnd('っ')
        .map { letter -> SmallVowels.indexOf(letter).let { if (it < 0) letter else Vowels[it] } }
        .joinToString("")
    val sign = when (after) {
        '?', '？' -> "?"
        '!', '！' -> "!"
        else -> ""
    }
    // However long somebody screams, it is the same scream.
    val short = plain.replace(Stretched) { it.value.take(2) }.replace("ーー", "ー")
    val long = plain.replace(Stretched) { it.value.take(3) }
    val forms = listOf(plain, long, short, short.replace("ー", ""), short.replace(Doubled, "$1"))
    for (form in forms) {
        if (sign == "?") Sounds["$form？"]?.let { return it }
        if (sign.isNotEmpty()) Sounds[form + sign]?.let { return it }
        if (sign == "!") Sounds["$form！"]?.let { return it }
        Sounds[form]?.let { return it }
    }
    return Lone[plain]?.replaceFirstChar { it.uppercase() } ?: repeated(plain)
}

// A sound said many times over, such as one of somebody who nods a lot, is written a few times.
private fun repeated(sound: String): String? {
    for (size in 1..sound.length / 3) {
        if (sound.length % size != 0) continue
        val part = sound.take(size)
        if (part.repeat(sound.length / size) != sound) continue
        return Sounds[part]?.let { word -> "$word, ${word.lowercase()}, ${word.lowercase()}" }
    }
    return null
}

// How much of a text must be the same two letters for it to be one sound said over and over, and how long it must be at least.
private const val SameTwo = 0.8f
private const val LongChant = 8

// A long run of one sound, which the reader loses count of and puts other letters into, as three of it. Null for any other text.
internal fun chantIn(text: String): String? {
    val letters = text.filter { it.isLetter() && it !in SmallVowels && it !in EndedShort.joinToString("") }
    if (letters.length < LongChant) return null
    val most = letters
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(2)
    if (most.sumOf { it.value } < letters.length * SameTwo) return null
    val one = most.first().key.toString()
    val other = most.last().key.toString()
    // Which of the two letters comes first is told by which way round they are a sound.
    return listOf(one + other, other + one, one).firstOrNull { it in Sounds }?.repeat(3)
}

private val Stretched = Regex("(.)\\1{2,}")
private val Doubled = Regex("(.)\\1+")

// Whether words on the art are a sound, such as a slam or a heartbeat, which belongs to the picture: a few sound letters of Japanese, one or two Chinese characters, or a single word of other letters. Korean is hardly ever written in columns, so a few such letters below each other are strokes of a sound too.
internal fun String.isSound(inColumns: Boolean): Boolean {
    val letters = filter { it.isLetter() }
    return when {
        letters.all { it.code in 0x3040..0x30FF } -> letters.length <= SoundLetters
        letters.any { it.isKorean() } -> letters.length <= SoundKorean && (inColumns || none { it.isWhitespace() })
        letters.any { it.isEastern() } -> letters.length <= SoundCharacters
        else -> none { it.isWhitespace() }
    }
}
