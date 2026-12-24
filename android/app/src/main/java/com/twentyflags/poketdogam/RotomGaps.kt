package com.twentyflags.poketdogam

/**
 * 도감에 없는 먹이, 사는 곳, 습성을 물었을 때 로토무가 할 말을 고른다.
 *
 * 로토무의 도감은 아직 조사 중이라는 설정이다. 대화 모델은 빈 내용을 자주 지어내므로 정해진 문장으로만 답한다.
 * 이어서 아이가 짐작을 말하면 반갑게 받아 주되, 맞다고 하지 않는다.
 */
class RotomGaps {
    /** 도감에 비어 있을 수 있는 항목. */
    enum class Topic { Food, Place, Habit }

    private var gapTurn = 0
    private var guessTurn = 0

    /** 이번 말에 모른다고 답한 문장. 아니면 null이다. */
    private var said: String? = null

    /** 바로 앞 말에 모른다고 답한 문장. 아이의 짐작은 이 문장이 있을 때만 받는다. */
    private var previous: String? = null

    /** 아이가 새로 말할 때마다 먼저 부른다. 그 사이 다른 질문을 했으면 예전 답에 이어 대꾸하지 않는다. */
    fun nextTurn() {
        previous = said
        said = null
    }

    /** 자료가 없다고 답한다. 같은 말을 되풀이하지 않게 문장을 차례로 바꾼다. */
    fun answer(topic: Topic): String {
        val lines = LINES.getValue(topic)
        return lines[gapTurn++ % lines.size].also { said = it }
    }

    /**
     * 자료가 없다는 답에 이어진 아이의 말에 대꾸한다. 짐작으로 볼 수 없는 말이면 null이다.
     * 안전 문장과 도감 질문을 먼저 확인한 뒤에 불러야 한다.
     * 생각을 묻는 문장("…것 같아?") 뒤에만 "사과!" 같은 짧은 말도 짐작으로 본다.
     */
    fun replyToGuess(text: String): String? {
        val short = (previous ?: return null).endsWith("?")
        return when {
            NOT_SURE.containsMatchIn(text) -> "괜찮아, 나도 아직 몰라! 천천히 같이 알아보자-로!"
            QUESTION.containsMatchIn(text) -> null
            GUESS.containsMatchIn(text) || (short && text.length <= SHORT && !SMALL_TALK.containsMatchIn(text)) ->
                if (PEOPLE.containsMatchIn(text)) "으악, 그건 조금 무서운데? 도감에 그런 이야기는 없어-로!"
                else GUESS_REPLIES[guessTurn++ % GUESS_REPLIES.size]
            else -> null
        }
    }

    /** 대화 창을 닫을 때 부른다. 문장 차례는 그대로 둔다. */
    fun forget() {
        said = null
        previous = null
    }

    private companion object {
        /** 짧은 짐작으로 볼 수 있는 가장 긴 글자 수. */
        const val SHORT = 12

        val LINES = mapOf(
            Topic.Food to listOf(
                "뭘 먹는지는 아직 조사 중이야! 넌 뭘 먹을 것 같아?",
                "그건 아직 도감에 기록이 없어! 같이 알아내 보자-로!",
                "박사님들도 아직 연구하고 있을지 몰라! 뭘 먹는지 알게 되면 나한테도 알려 줘-로!",
            ),
            Topic.Place to listOf(
                "어디 사는지는 아직 조사 중이야! 넌 어디에 살 것 같아?",
                "그건 아직 도감에 기록이 없어! 같이 알아내 보자-로!",
                "박사님들도 아직 찾고 있을지 몰라! 어디 사는지 알게 되면 나한테도 알려 줘-로!",
            ),
            Topic.Habit to listOf(
                "어떤 습성이 있는지는 아직 조사 중이야! 넌 어떨 것 같아?",
                "그건 아직 도감에 기록이 없어! 같이 알아내 보자-로!",
                "박사님들도 아직 연구하고 있을지 몰라! 새로 알게 되면 나한테도 알려 줘-로!",
            ),
        )

        val GUESS_REPLIES = listOf(
            "오, 재미있는 생각이야! 정말 그런지는 아직 몰라. 같이 알아보자-로!",
            "그럴 수도 있겠다! 아직 도감에는 없으니까 우리의 짐작으로 기억해 두자-로!",
            "찌릿! 멋진 짐작이야! 맞는지는 더 조사해 봐야 해-로!",
        )

        val NOT_SURE = Regex("몰라|모르겠|글쎄|(?:^|\\s)(?:너는|넌|로토무는)\\s*(?:\\?|$|(?:뭐|뭘|어디|어떻게|어떨).*(?:같아|생각))")
        val GUESS = Regex("(?:것|거|꺼)\\s*같|아닐까|(?:먹|살|좋아하|지내)(?:을|ㄹ)?\\s*(?:걸|겠)|(?:먹을|살|좋아할|지낼)\\s*(?:거야|거지|걸)")
        val QUESTION = Regex("왜|뭐|뭘|누구|누가|언제|어디|어떻게|어떤|무슨|몇|얼마")
        val SMALL_TALK = Regex(
            "^(?:응|어|네|아니|아냐|그래|좋아|싫어|알았|알겠|고마|안녕|그만|재미|재밌|심심|미안|우와|와|하하|ㅋ|ㅎ)|" +
                "줘[\\s!.]*$|놀자|하자|보자|찾자|배고|졸려",
        )
        val PEOPLE = Regex("사람|아이|아기|어린이|엄마|아빠|친구|(?:^|\\s)(?:나|나를|날|너|너를|널)(?:\\s|$)")
    }
}
