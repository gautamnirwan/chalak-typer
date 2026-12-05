package com.chalaktyper.dictionary

/**
 * Lightweight built-in conversational vocabulary (English + everyday Hinglish) so prefix & next-word
 * suggestions respond immediately before the user builds a large personal typing history.
 */
object BaselineVocabulary {

    val words: List<String> = listOf(
        // Core high-frequency English
        "the", "you", "for", "that", "this", "with", "have", "from", "they", "will",
        "would", "there", "their", "what", "about", "which", "when", "make", "like", "time",
        "just", "know", "take", "people", "into", "year", "your", "good", "some", "could",
        "them", "other", "than", "then", "now", "look", "only", "come", "its", "over",
        "think", "also", "back", "after", "use", "work", "first", "well", "way", "even",
        "want", "because", "any", "these", "give", "day", "most", "need", "should", "very",
        // Messaging & workplace staples
        "hello", "hey", "hi", "please", "thank", "thanks", "sorry", "okay", "sure", "great",
        "awesome", "perfect", "cool", "nice", "yes", "yeah", "nope", "maybe", "probably", "actually",
        "morning", "afternoon", "evening", "night", "today", "tomorrow", "tonight", "yesterday", "soon", "later",
        "meeting", "call", "message", "reply", "send", "sent", "check", "checked", "update", "updated",
        "working", "going", "coming", "doing", "getting", "looking", "waiting", "talking", "trying", "helping",
        "always", "never", "sometimes", "already", "still", "right", "wrong", "ready", "busy", "free",
        "office", "home", "lunch", "dinner", "coffee", "break", "weekend", "monday", "tuesday", "wednesday",
        "thursday", "friday", "saturday", "sunday", "schedule", "calendar", "minutes", "hours", "almost", "done",
        "finished", "started", "reach", "reached", "reaching", "leaving", "on", "way", "here", "where",
        "please", "kindly", "confirm", "confirmed", "shared", "sharing", "attached", "document", "report", "project",
        "team", "client", "friend", "family", "brother", "sister", "happy", "birthday", "congratulations", "welcome",
        "love", "miss", "care", "safe", "drive", "travel", "flight", "train", "weather", "rain",
        "phone", "battery", "charging", "network", "internet", "password", "account", "settings", "keyboard", "android",
        "understand", "understood", "question", "answer", "problem", "issue", "fixed", "working", "better", "best",
        "everything", "everyone", "someone", "something", "nothing", "anything", "another", "before", "between", "through",
        // Everyday Hinglish texting vocabulary
        "bhai", "yaar", "dost", "haan", "nahi", "theek", "acha", "accha", "chalo", "chal",
        "kal", "aaj", "abhi", "baad", "kya", "kaise", "kahan", "kab", "kyun", "kaun",
        "kar", "raha", "rahi", "hoon", "hain", "hua", "hui", "karo", "karna", "karenge",
        "bata", "batao", "samajh", "baat", "ghar", "khana", "chai", "paani", "kaam", "milte",
        "jaldi", "thoda", "zyada", "bahut", "bilkul", "shukriya", "namaste", "sahi", "mast", "zabardast"
    )

    val starterBigrams: Map<String, List<String>> = mapOf(
        "good" to listOf("morning", "night", "evening", "luck"),
        "thank" to listOf("you", "god"),
        "thanks" to listOf("a", "for", "bro"),
        "how" to listOf("are", "is", "about", "was"),
        "are" to listOf("you", "we", "they"),
        "i" to listOf("am", "will", "have", "think"),
        "i'm" to listOf("good", "on", "sorry", "busy"),
        "on" to listOf("my", "the", "time"),
        "my" to listOf("way", "friend", "office"),
        "see" to listOf("you", "soon"),
        "talk" to listOf("to", "soon", "later"),
        "let" to listOf("me", "us", "you"),
        "can" to listOf("you", "we", "i"),
        "will" to listOf("be", "send", "check", "call"),
        "please" to listOf("check", "send", "share", "confirm"),
        "kya" to listOf("haal", "kar", "hua", "baat"),
        "theek" to listOf("hai", "hoon", "bro"),
        "kal" to listOf("milte", "subah", "sham")
    )
}
