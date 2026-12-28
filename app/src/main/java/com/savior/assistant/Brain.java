package com.savior.assistant;

import java.util.*;

/** Savior's own tiny AI: a softmax classifier over words and letter groups, trained on the phone. */
public class Brain {
    public static final String OPEN="open", CHAT="chat", VIDEO="video", CAMERA="camera", BATTERY="battery",
            HEAT="heat", STORAGE="storage", RAM="ram", PHONE="phone", HELLO="hello", NONE="none";

    /* The textbook. Add sentences here to teach it. */
    static final String[][] LESSONS = {
        {OPEN,"open","open this app","open the app","launch","start the app","run app","go to app","buka","buka app","tolong buka","help me open","can you open","i want to open","show me the app","take me to","打开"},
        {CHAT,"i want to chat","i wanna text someone","send a message","i want to message my friend","reply my friend","nak chat","nak mesej kawan","text my friend","let me chat","i need to message someone","chat with people"},
        {VIDEO,"i want to watch videos","watch something","i am bored show me videos","nak tengok video","let me watch","play some videos","i want to see videos","entertain me with video"},
        {CAMERA,"take a photo","take a picture","i want to snap","selfie","nak ambil gambar","snap a pic","capture this","i want to shoot a photo"},
        {BATTERY,"battery","how much battery","battery level","how much battery left","bateri berapa","bateri tinggal berapa","is my battery low","do i need to charge","power left","电量"},
        {HEAT,"why so hot","is my phone hot","phone temperature","phone heating","how hot is it","phone panas","kenapa panas","overheating","my phone feels warm"},
        {STORAGE,"storage","how much storage left","is my phone full","space left","memory full cannot save","storan penuh ke","ruang tinggal berapa","how much space do i have"},
        {RAM,"ram","how much ram","ram free","why is my phone lagging","phone very slow","phone lag","kenapa phone slow","it keeps hanging"},
        {PHONE,"how is my phone","phone condition","check my phone","tell me about my phone","phone status","phone health","macam mana phone aku","check phone saya","is my phone okay","give me a report"},
        {HELLO,"hi","hello","hey","hey savior","hi savior","yo savior","good morning","what can you do","help","helo","apa khabar"},
        {NONE,"what is the capital of france","tell me a joke","who are you dating","write me an essay","what is the weather tomorrow","solve this math question","why is the sky blue","cook me dinner","i feel like dancing","who won the match","buy me a car","sing a song for me"}
    };

    private final List<String> labels = new ArrayList<String>();
    private final Map<String,Integer> vocab = new HashMap<String,Integer>();
    private final double[][] w;

    public Brain() {
        List<int[]> x = new ArrayList<int[]>(); List<Integer> y = new ArrayList<Integer>();
        for (String[] l : LESSONS) {
            int c = labels.size(); labels.add(l[0]);
            for (int i = 1; i < l.length; i++) {
                List<String> f = features(l[i]);
                int[] ids = new int[f.size()];
                for (int k = 0; k < ids.length; k++) {
                    Integer id = vocab.get(f.get(k));
                    if (id == null) { id = vocab.size(); vocab.put(f.get(k), id); }
                    ids[k] = id;
                }
                x.add(ids); y.add(c);
            }
        }
        w = new double[labels.size()][vocab.size() + 1];
        Random r = new Random(7);
        List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < x.size(); i++) order.add(i);
        for (int epoch = 0; epoch < 120; epoch++) {          // practise: guess, check, adjust
            Collections.shuffle(order, r);
            for (int i : order) {
                double[] p = probs(x.get(i));
                for (int c = 0; c < p.length; c++) {
                    double step = 0.25 * ((c == y.get(i) ? 1 : 0) - p[c]);
                    double v = 1.0 / Math.sqrt(x.get(i).length + 1);
                    for (int id : x.get(i)) w[c][id] += step * v;
                    w[c][vocab.size()] += step * 0.1;
                }
            }
        }
    }

    private double[] probs(int[] ids) {
        double[] p = new double[labels.size()];
        double v = 1.0 / Math.sqrt(ids.length + 1), max = -1e9, sum = 0;
        for (int c = 0; c < p.length; c++) {
            double s = w[c][vocab.size()];
            for (int id : ids) s += w[c][id] * v;
            p[c] = s; max = Math.max(max, s);
        }
        for (int c = 0; c < p.length; c++) { p[c] = Math.exp(p[c] - max); sum += p[c]; }
        for (int c = 0; c < p.length; c++) p[c] /= sum;
        return p;
    }

    static String clean(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static List<String> features(String s) {
        List<String> f = new ArrayList<String>();
        for (String word : clean(s).split(" ")) {
            if (word.length() == 0) continue;
            f.add("w:" + word);
            String p = "^" + word + "$";
            for (int i = 0; i + 3 <= p.length(); i++) f.add(p.substring(i, i + 3));
        }
        return f;
    }

    public String understand(String text) {
        List<Integer> ids = new ArrayList<Integer>();
        for (String f : features(text)) { Integer id = vocab.get(f); if (id != null) ids.add(id); }
        if (ids.isEmpty()) return NONE;
        int[] a = new int[ids.size()];
        for (int i = 0; i < a.length; i++) a[i] = ids.get(i);
        double[] p = probs(a);
        int best = 0;
        for (int c = 1; c < p.length; c++) if (p[c] > p[best]) best = c;
        return p[best] < 0.4 ? NONE : labels.get(best);
    }

    private static final Set<String> OPEN_WORDS = new HashSet<String>(Arrays.asList("open","launch","start","run","buka","打开"));

    public static boolean saysOpen(String text) {
        for (String w : clean(text).split(" ")) if (OPEN_WORDS.contains(w) || w.startsWith("打开")) return true;
        return false;
    }

    /** Index of the installed app named in the sentence, or -1. */
    public static int findApp(String text, List<String> names) {
        String[] words = clean(text).replace("打开", " ").trim().split(" +");
        int best = -1; double bestScore = 0;
        for (int i = 0; i < names.size(); i++) {
            String n = clean(names.get(i)).replace(" ", "");
            if (n.length() == 0) continue;
            for (int a = 0; a < words.length; a++) {
                String chunk = "";
                for (int b = a; b < words.length && b < a + 4; b++) {
                    chunk += words[b];
                    double s = 0;
                    if (chunk.equals(n)) s = 100 + n.length();
                    else if (n.length() >= 5 && chunk.length() >= 4 && distance(chunk, n) <= (n.length() >= 8 ? 2 : 1)) s = 50 + n.length();
                    if (s > bestScore) { bestScore = s; best = i; }
                }
            }
        }
        if (best >= 0 || !saysOpen(text)) return best;
        // "open maybank" should find "Maybank2u"
        for (String w : words) {
            if (w.length() < 4 || OPEN_WORDS.contains(w)) continue;
            for (int i = 0; i < names.size(); i++)
                if (clean(names.get(i)).replace(" ", "").startsWith(w)) return i;
        }
        return -1;
    }

    static int distance(String a, String b) {
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int prev = d[0]; d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int t = d[j];
                d[j] = Math.min(Math.min(d[j] + 1, d[j - 1] + 1), prev + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                prev = t;
            }
        }
        return d[b.length()];
    }
}
