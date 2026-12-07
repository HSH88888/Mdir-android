package com.hsh.mdir;

/**
 * 두벌식 한글 조합기.
 *
 * 풀 키보드의 `한/영` 이 켜졌을 때 라틴 글쇠를 한글 음절로 조합한다.
 * 화면(입력칸)에는 조합 중인 글자 하나만 남으므로, 조합기는 "몇 글자를 지우고
 * 무엇을 넣을지"(delete + insert)만 알려 준다.
 *
 *   dkssud  → 안녕
 *   gksrmf  → 한글
 *   rkqtk   → 가바   (받침 ㅂ 이 다음 음절 첫소리로 넘어감)
 *   rhk     → 과     (ㅗ + ㅏ = ㅘ)
 */
final class Hangul {

    /** 초성 19자 (쌍자음 포함). */
    private static final String L = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
    /** 중성 21자. */
    private static final String V = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ";
    /** 종성 28자 (0번은 받침 없음). */
    private static final String T = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";

    /** 첫소리 글쇠 (두벌식). */
    private static final String LEAD_KEYS = "rsefaqtdwczxvg";
    private static final String LEAD_JAMO = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ";

    /** 홀소리 글쇠. */
    private static final String VOWEL_KEYS = "koijpuhynbml";
    private static final String VOWEL_JAMO = "ㅏㅐㅑㅓㅔㅕㅗㅛㅜㅠㅡㅣ";

    /** 겹모음 (ㅗ+ㅏ=ㅘ …). */
    private static final String[] VOWEL_PAIRS = {
            "ㅗㅏㅘ", "ㅗㅐㅙ", "ㅗㅣㅚ", "ㅜㅓㅝ", "ㅜㅔㅞ", "ㅜㅣㅟ", "ㅡㅣㅢ",
    };

    /** 겹받침. (쓸 일은 드물지만 규칙은 갖춰 둔다) */
    private static final String[] FINAL_PAIRS = {
            "ㄱㅅㄳ", "ㄴㅈㄵ", "ㄴㅎㄶ", "ㄹㄱㄺ", "ㄹㅁㄻ", "ㄹㅂㄼ",
            "ㄹㅅㄽ", "ㄹㅌㄾ", "ㄹㅍㄿ", "ㄹㅎㅀ", "ㅂㅅㅄ",
    };

    /** LEAD_JAMO 인덱스 → 초성 L 인덱스. */
    private static final int[] LEAD_INDEX = new int[LEAD_JAMO.length()];
    /** VOWEL_JAMO 인덱스 → 중성 V 인덱스 (V 는 ㅒ·ㅖ 를 포함해 21자). */
    private static final int[] VOWEL_INDEX = new int[VOWEL_JAMO.length()];

    static {
        for (int i = 0; i < LEAD_JAMO.length(); i++) {
            LEAD_INDEX[i] = L.indexOf(LEAD_JAMO.charAt(i));
        }
        for (int i = 0; i < VOWEL_JAMO.length(); i++) {
            VOWEL_INDEX[i] = V.indexOf(VOWEL_JAMO.charAt(i));
        }
    }

    /** 조합 결과: 입력칸에서 `delete` 글자를 지우고 `insert` 를 넣는다. */
    static final class Out {
        final int delete;
        final String insert;

        Out(int delete, String insert) {
            this.delete = delete;
            this.insert = insert;
        }
    }

    private boolean composing;
    private int lead;
    private int vowel;
    private int tail;
    /** 조합 중인 홀로 선 자모 (예: "ㄱ", "ㅏ"). 없으면 null. */
    private String lone;

    /** 라틴 글쇠를 한글 자모로 (키캡 표시용). 매핑이 없으면 그대로. */
    static char jamoLabel(char latin) {
        char lower = Character.toLowerCase(latin);
        int i = LEAD_KEYS.indexOf(lower);
        if (i >= 0) return LEAD_JAMO.charAt(i);
        i = VOWEL_KEYS.indexOf(lower);
        if (i >= 0) return VOWEL_JAMO.charAt(i);
        return latin;
    }

    /** 조합 상태를 버린다 (커서 이동·다른 자리 입력 뒤). */
    void reset() {
        composing = false;
        lone = null;
        lead = 0;
        vowel = 0;
        tail = 0;
    }

    boolean isComposing() {
        return composing;
    }

    static char syllable(int lead, int vowel, int tail) {
        return (char) (0xAC00 + (lead * 21 + vowel) * 28 + tail);
    }

    Out type(char latin) {
        char key = Character.toLowerCase(latin);
        int leadIdx = LEAD_KEYS.indexOf(key);
        int vowelIdx = VOWEL_KEYS.indexOf(key);
        if (leadIdx >= 0) return typeConsonant(leadIdx);
        if (vowelIdx >= 0) return typeVowel(vowelIdx);
        // 숫자·문장부호 등은 조합을 끝내고 그대로 넣는다.
        reset();
        return new Out(0, String.valueOf(latin));
    }

    private Out typeConsonant(int leadIdx) {
        String jamo = String.valueOf(LEAD_JAMO.charAt(leadIdx));
        if (composing && lone == null) {
            int asTail = T.indexOf(jamo);
            if (tail == 0 && asTail > 0) {
                tail = asTail;
                return new Out(1, String.valueOf(syllable(lead, vowel, tail)));
            }
            if (tail > 0) {
                String merged = pairFinal(String.valueOf(T.charAt(tail)), jamo);
                if (merged != null) {
                    int idx = T.indexOf(merged);
                    if (idx > 0) {
                        tail = idx;
                        return new Out(1, String.valueOf(syllable(lead, vowel, tail)));
                    }
                }
            }
        }
        // 앞 글자를 끝내고 이 자음을 홀로 세운다.
        reset();
        composing = true;
        lone = jamo;
        return new Out(0, jamo);
    }

    private Out typeVowel(int vowelKeyIndex) {
        // 글쇠 순서(12개)가 아니라 중성 21자 기준 인덱스로 바꿔 쓴다.
        int vowelIdx = VOWEL_INDEX[vowelKeyIndex];
        String jamo = String.valueOf(V.charAt(vowelIdx));
        if (composing && lone != null) {
            // "ㄱ" + "ㅏ" → "가"
            int li = LEAD_JAMO.indexOf(lone.charAt(0));
            if (li >= 0) {
                lone = null;
                composing = true;
                lead = LEAD_INDEX[li];
                vowel = vowelIdx;
                tail = 0;
                return new Out(1, String.valueOf(syllable(lead, vowel, tail)));
            }
        }
        if (composing && lone == null && vowel >= 0) {
            if (tail == 0) {
                String merged = pairVowel(String.valueOf(V.charAt(vowel)), jamo);
                if (merged != null) {
                    vowel = V.indexOf(merged);
                    return new Out(1, String.valueOf(syllable(lead, vowel, tail)));
                }
            } else {
                // 받침을 다음 음절의 첫소리로 넘긴다: "갑" + "ㅏ" → "가바"
                String tailJamo = String.valueOf(T.charAt(tail));
                char prev = syllable(lead, vowel, 0);
                int ni = LEAD_JAMO.indexOf(tailJamo);
                if (ni >= 0) {
                    reset();
                    composing = true;
                    lead = LEAD_INDEX[ni];
                    vowel = vowelIdx;
                    tail = 0;
                    return new Out(1, prev + String.valueOf(syllable(lead, vowel, tail)));
                }
                // 겹받침은 뒤 자음을 다음 음절로 넘긴다: 값 + ㅏ → 갑사
                String[] split = splitFinal(tailJamo);
                if (split != null) {
                    int keep = T.indexOf(split[0]);
                    int nextLead = LEAD_JAMO.indexOf(split[1]);
                    if (keep > 0 && nextLead >= 0) {
                        char kept = syllable(lead, vowel, keep);
                        reset();
                        composing = true;
                        lead = LEAD_INDEX[nextLead];
                        vowel = vowelIdx;
                        tail = 0;
                        return new Out(1, kept + String.valueOf(syllable(lead, vowel, tail)));
                    }
                }
                reset();
                composing = true;
                lone = tailJamo;
                return new Out(1, prev + tailJamo);
            }
        }
        reset();
        return new Out(0, jamo);
    }

    private static String pairVowel(String a, String b) {
        for (String p : VOWEL_PAIRS) {
            if (p.startsWith(a + b)) return p.substring(2);
        }
        return null;
    }

    /** 겹받침을 둘로: "ㅄ" → {"ㅂ","ㅅ"}. */
    private static String[] splitFinal(String jamo) {
        for (String p : FINAL_PAIRS) {
            if (p.substring(2).equals(jamo)) {
                return new String[]{p.substring(0, 1), p.substring(1, 2)};
            }
        }
        return null;
    }

    private static String pairFinal(String a, String b) {
        for (String p : FINAL_PAIRS) {
            if (p.startsWith(a + b)) return p.substring(2);
        }
        return null;
    }

    /** 글쇠 문자열을 그대로 조합해 본다 (시험용). */
    static String typeAll(String keys) {
        Hangul h = new Hangul();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.length(); i++) {
            Out o = h.type(keys.charAt(i));
            for (int k = 0; k < o.delete && sb.length() > 0; k++) {
                sb.deleteCharAt(sb.length() - 1);
            }
            sb.append(o.insert);
        }
        return sb.toString();
    }
}
