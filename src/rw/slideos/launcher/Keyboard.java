package rw.slideos.launcher;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.util.ArrayList;
import java.util.List;

/** The SlideOS keyboard: black glass keys, drawn natively so typing stays fast. */
public class Keyboard extends InputMethodService {

    // ---------- key model ----------
    static final int CHAR = 0, SHIFT = 1, DEL = 2, ENTER = 3, MODE = 4, SPACE = 5;

    static final class Key {
        final int type; final String label; final float weight; final String target; final String alt;
        final RectF r = new RectF();
        Key(int type, String label, float weight, String target, String alt) {
            this.type = type; this.label = label; this.weight = weight; this.target = target; this.alt = alt;
        }
    }
    static Key ch(String s) { return new Key(CHAR, s, 1, null, null); }
    static Key ch(String s, String alt) { return new Key(CHAR, s, 1, null, alt); }

    static final String LETTERS = "letters", SYM1 = "sym1", SYM2 = "sym2", EMOJI = "emoji";

    private List<List<Key>> layout(String name) {
        List<List<Key>> rows = new ArrayList<>();
        switch (name) {
            case LETTERS: {
                String top = "qwertyuiop", digits = "1234567890";
                List<Key> r1 = new ArrayList<>();
                for (int i = 0; i < top.length(); i++) r1.add(ch(String.valueOf(top.charAt(i)), String.valueOf(digits.charAt(i))));
                rows.add(r1);
                rows.add(chars("asdfghjkl"));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key(SHIFT, "", 1.5f, null, null));
                r3.addAll(chars("zxcvbnm"));
                r3.add(new Key(DEL, "", 1.5f, null, null));
                rows.add(r3);
                break;
            }
            case SYM1: {
                rows.add(chars("1234567890"));
                rows.add(chars("@#$_&-+()/"));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key(MODE, "=\\<", 1.5f, SYM2, null));
                r3.addAll(chars("*\"':;!?"));
                r3.add(new Key(DEL, "", 1.5f, null, null));
                rows.add(r3);
                break;
            }
            case SYM2: {
                rows.add(chars("~`|•√π÷×¶∆"));
                rows.add(chars("£€¥^°={}\\%"));
                List<Key> r3 = new ArrayList<>();
                r3.add(new Key(MODE, "?123", 1.5f, SYM1, null));
                r3.addAll(chars("©®™[]<>"));
                r3.add(new Key(DEL, "", 1.5f, null, null));
                rows.add(r3);
                break;
            }
            case EMOJI: {
                rows.add(emojis("😀 😂 🥰 😍 😊 😉 😎 🤔"));
                rows.add(emojis("😢 😭 😡 👍 👎 👏 🙏 💪"));
                List<Key> r3 = emojis("❤️ 🔥 ✨ 🎉 💯 ✅ 👌");
                r3.add(new Key(DEL, "", 1f, null, null));
                rows.add(r3);
                break;
            }
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(new Key(MODE, LETTERS.equals(name) ? "?123" : "ABC", 1.5f, LETTERS.equals(name) ? SYM1 : LETTERS, null));
        bottom.add(new Key(MODE, EMOJI.equals(name) ? "?123" : "☺", 1f, EMOJI.equals(name) ? SYM1 : EMOJI, null));
        bottom.add(ch(","));
        bottom.add(new Key(SPACE, "", 4f, null, null));
        bottom.add(ch(".", "…"));
        bottom.add(new Key(ENTER, "", 1.5f, null, null));
        rows.add(bottom);
        return rows;
    }
    private static List<Key> chars(String s) {
        List<Key> l = new ArrayList<>();
        int i = 0;
        while (i < s.length()) { int n = Character.charCount(s.codePointAt(i)); l.add(ch(s.substring(i, i + n))); i += n; }
        return l;
    }
    private static List<Key> emojis(String s) {
        List<Key> l = new ArrayList<>();
        for (String e : s.split(" ")) l.add(ch(e));
        return l;
    }

    // ---------- state ----------
    private KeyView view;
    private String mode = LETTERS;
    private int shift;            // 0 off, 1 next letter, 2 caps lock
    private long lastShiftTap;
    private long lastSpace;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override public View onCreateInputView() {
        view = new KeyView(this);
        view.setLayout(layout(mode));
        return view;
    }

    // What we know of the text just before the cursor, built from our own key presses.
    // Asking the app for it can block the keyboard for 2 s (the launcher's web view never
    // answers), so we only ask in the background, when the cursor jumps somewhere new.
    private StringBuilder recent;          // null = unknown
    private boolean recentFromStart;       // recent holds everything back to the field start
    private int expectPos = -1;            // where our own edits should leave the cursor
    private final java.util.ArrayDeque<long[]> expected = new java.util.ArrayDeque<>();
    private int askSeq;
    private final java.util.concurrent.ExecutorService asker = java.util.concurrent.Executors.newSingleThreadExecutor();

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        String want = (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) ? SYM1 : LETTERS;
        if (!restarting || !want.equals(mode)) setMode(want);
        if (shift != 2) shift = 0;
        expected.clear();
        expectPos = info.initialSelStart;
        if (info.initialSelStart == 0 && info.initialSelEnd == 0) { recent = new StringBuilder(); recentFromStart = true; }
        else { recent = null; askBefore(); }
        autoCaps();
        if (view != null) { view.updateEnter(); view.invalidate(); }
    }

    @Override public void onUpdateSelection(int os, int oe, int ns, int ne, int cs, int ce) {
        super.onUpdateSelection(os, oe, ns, ne, cs, ce);
        long now = android.os.SystemClock.uptimeMillis();
        while (!expected.isEmpty() && now - expected.peekFirst()[1] > 2000) expected.pollFirst();
        boolean ours = ns == ne && ns == expectPos;
        if (!ours) for (long[] x : expected) if (x[0] == ns && ns == ne) { ours = true; break; }
        if (!ours) { expected.clear(); expectPos = ns; recent = null; if (ns == ne) askBefore(); }
        autoCaps();
    }

    private void moved(int delta) {
        if (expectPos < 0) return;
        expectPos = Math.max(0, expectPos + delta);
        expected.addLast(new long[] { expectPos, android.os.SystemClock.uptimeMillis() });
    }

    private void askBefore() {
        final int seq = ++askSeq;
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        asker.execute(new Runnable() { @Override public void run() {
            final CharSequence t = ic.getTextBeforeCursor(64, 0);
            ui.post(new Runnable() { @Override public void run() {
                if (seq != askSeq || t == null || recent != null) return;
                recent = new StringBuilder(t); recentFromStart = t.length() < 64; autoCaps();
            }});
        }});
    }

    private void setMode(String m) {
        mode = m;
        if (view != null) view.setLayout(layout(m));
    }

    private boolean isPassword() {
        EditorInfo e = getCurrentInputEditorInfo();
        if (e == null) return false;
        int v = e.inputType & InputType.TYPE_MASK_VARIATION;
        return v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }

    private void autoCaps() {
        if (shift == 2 || !LETTERS.equals(mode)) return;
        EditorInfo e = getCurrentInputEditorInfo();
        int want = 0;
        if (e != null && (e.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && !isPassword() && recent != null) {
            int t = e.inputType;
            int n = recent.length();
            char last = n > 0 ? recent.charAt(n - 1) : 0;
            boolean atStart = n == 0 && recentFromStart;
            if ((t & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0) want = 1;
            else if ((t & InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0) want = (atStart || Character.isWhitespace(last)) ? 1 : 0;
            else if ((t & InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0) {
                if (atStart || last == '\n') want = 1;
                else if (last == ' ') {
                    int i = n - 1; while (i >= 0 && recent.charAt(i) == ' ') i--;
                    char c = i >= 0 ? recent.charAt(i) : 0;
                    want = (c == '.' || c == '!' || c == '?' || (i < 0 && recentFromStart)) ? 1 : 0;
                }
            }
        }
        if (want != shift) { shift = want; if (view != null) view.invalidate(); }
    }

    private void remember(String s) {
        if (recent == null) return;
        recent.append(s);
        if (recent.length() > 64) { recent.delete(0, recent.length() - 64); recentFromStart = false; }
    }

    // ---------- actions ----------
    void type(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (LETTERS.equals(mode) && shift > 0 && s.length() == 1 && Character.isLetter(s.charAt(0))) s = s.toUpperCase();
        ic.commitText(s, 1);
        moved(s.length()); remember(s);
        if (shift == 1) { shift = 0; view.invalidate(); }
        if (!LETTERS.equals(mode) && "'".equals(s)) setMode(LETTERS);
        autoCaps();
    }

    void space() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long now = System.currentTimeMillis();
        int n = recent == null ? 0 : recent.length();
        if (now - lastSpace < 450 && n >= 2 && recent.charAt(n - 1) == ' '
                && Character.isLetterOrDigit(recent.charAt(n - 2)) && !isPassword()) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(1, 0);
            ic.commitText(". ", 1);
            ic.endBatchEdit();
            recent.setLength(n - 1); remember(". "); moved(1);
            lastSpace = 0;
        } else {
            ic.commitText(" ", 1);
            moved(1); remember(" ");
            lastSpace = now;
        }
        if (!LETTERS.equals(mode) && !EMOJI.equals(mode)) setMode(LETTERS);
        autoCaps();
    }

    void delete() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // A plain Delete key press: the text box itself handles selections and emoji,
        // and the keyboard never waits for the app to answer.
        long t = android.os.SystemClock.uptimeMillis();
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0, 0, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE));
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0, 0, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE));
        if (recent != null) {
            int n = recent.length();
            if (n == 0) { if (!recentFromStart) recent = null; }
            else {
                int cut = n >= 2 && Character.isSurrogatePair(recent.charAt(n - 2), recent.charAt(n - 1)) ? 2 : 1;
                recent.setLength(n - cut); moved(-cut);
                if (recent.length() == 0 && !recentFromStart) recent = null;
            }
        } else expectPos = -1;
        autoCaps();
    }

    int action() {
        EditorInfo e = getCurrentInputEditorInfo();
        if (e == null) return EditorInfo.IME_ACTION_NONE;
        if ((e.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return EditorInfo.IME_ACTION_NONE;
        if ((e.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return EditorInfo.IME_ACTION_NONE;
        return e.imeOptions & EditorInfo.IME_MASK_ACTION;
    }

    void enter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int a = action();
        if (a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(a);
        else {
            EditorInfo e = getCurrentInputEditorInfo();
            if (e != null && (e.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) { ic.commitText("\n", 1); moved(1); remember("\n"); autoCaps(); }
            else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        }
        autoCaps();
    }

    void shiftTap() {
        long now = System.currentTimeMillis();
        if (shift == 2) shift = 0;
        else if (shift == 1 && now - lastShiftTap < 400) shift = 2;
        else shift = shift == 0 ? 1 : 0;
        lastShiftTap = now;
        view.invalidate();
    }

    void moveCursor(int steps) {
        int code = steps < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
        for (int i = 0; i < Math.abs(steps); i++) sendDownUpKeyEvents(code);
    }

    void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        InputConnection ic = getCurrentInputConnection();
        if (cm == null || ic == null || !cm.hasPrimaryClip()) return;
        ClipData c = cm.getPrimaryClip();
        if (c == null || c.getItemCount() == 0) return;
        CharSequence t = c.getItemAt(0).coerceToText(this);
        if (!TextUtils.isEmpty(t)) { ic.commitText(t, 1); moved(t.length()); remember(t.toString()); autoCaps(); }
    }

    void pickKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showInputMethodPicker();
    }

    // ---------- the view ----------
    final class KeyView extends View {
        final float dp = getResources().getDisplayMetrics().density;
        final float barH = 42 * dp, rowH = 54 * dp, gap = 6 * dp, side = 4 * dp, bottomPad = 8 * dp;
        List<List<Key>> rows = new ArrayList<>();
        final Paint keyFill = new Paint(Paint.ANTI_ALIAS_FLAG), keyLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint(), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG), pressFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG), bubbleText = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF pasteBtn = new RectF(), pickBtn = new RectF(), hideBtn = new RectF();
        final SparseArray<Key> down = new SparseArray<>();
        String enterLabel = null; int enterIcon = 0; // 0 newline, 1 search, 2 go/next arrow
        Key bubbleKey;

        // long-press / repeat / space-drag state (first finger only)
        Key holdKey; int holdId = -1; boolean held; float holdX, lastCursorX; boolean dragging;

        KeyView(Context c) {
            super(c);
            keyLine.setStyle(Paint.Style.STROKE); keyLine.setStrokeWidth(1 * dp); keyLine.setColor(0x24FFFFFF);
            text.setColor(0xFFFFFFFF); text.setTextAlign(Paint.Align.CENTER); text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            small.setColor(0x8CFFFFFF); small.setTextAlign(Paint.Align.CENTER); small.setTextSize(10 * dp);
            icon.setColor(0xFFFFFFFF); icon.setStyle(Paint.Style.STROKE); icon.setStrokeWidth(1.8f * dp);
            icon.setStrokeCap(Paint.Cap.ROUND); icon.setStrokeJoin(Paint.Join.ROUND);
            pressFill.setColor(0x47FFFFFF);
            bubble.setColor(0xFF2A2547);
            bubbleText.setColor(0xFFFFFFFF); bubbleText.setTextAlign(Paint.Align.CENTER); bubbleText.setTextSize(30 * dp);
            setHapticFeedbackEnabled(true);
        }

        void setLayout(List<List<Key>> r) { rows = r; layoutKeys(); updateEnter(); invalidate(); }

        void updateEnter() {
            int a = action();
            enterIcon = 0; enterLabel = null;
            switch (a) {
                case EditorInfo.IME_ACTION_SEARCH: enterIcon = 1; break;
                case EditorInfo.IME_ACTION_GO: enterLabel = "Go"; break;
                case EditorInfo.IME_ACTION_SEND: enterLabel = "Send"; break;
                case EditorInfo.IME_ACTION_NEXT: enterLabel = "Next"; break;
                case EditorInfo.IME_ACTION_DONE: enterLabel = "Done"; break;
                case EditorInfo.IME_ACTION_PREVIOUS: enterLabel = "Back"; break;
            }
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            int height = (int) (barH + 4 * rowH + 3 * gap + bottomPad);
            setMeasuredDimension(width, height);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            layoutKeys();
            bg.setShader(new LinearGradient(0, 0, 0, h, 0xFF0B0918, 0xFF000000, Shader.TileMode.CLAMP));
            glow.setShader(new RadialGradient(w * 0.85f, 0, w * 0.7f, 0x387B5CFF, 0x007B5CFF, Shader.TileMode.CLAMP));
            float bw = 46 * dp;
            pasteBtn.set(side + 4 * dp, 4 * dp, side + 4 * dp + bw, barH - 4 * dp);
            hideBtn.set(w - side - 4 * dp - bw, 4 * dp, w - side - 4 * dp, barH - 4 * dp);
            pickBtn.set(hideBtn.left - bw - 4 * dp, 4 * dp, hideBtn.left - 4 * dp, barH - 4 * dp);
        }

        void layoutKeys() {
            int w = getWidth();
            if (w == 0) return;
            float unit = (w - 2 * side) / 10f;
            for (int ri = 0; ri < rows.size(); ri++) {
                List<Key> row = rows.get(ri);
                float total = 0;
                for (Key k : row) total += k.weight;
                float u = total > 10 ? (w - 2 * side) / total : unit;
                float x = side + ((w - 2 * side) - total * u) / 2f;
                float top = barH + ri * (rowH + gap);
                for (Key k : row) {
                    k.r.set(x + gap / 2, top, x + k.weight * u - gap / 2, top + rowH);
                    x += k.weight * u;
                }
            }
        }

        private void keyPaint(Key k, Canvas c, boolean pressed) {
            float rad = 12 * dp;
            boolean special = k.type != CHAR && k.type != SPACE;
            if (k.type == ENTER) {
                accent.setShader(new LinearGradient(k.r.left, k.r.top, k.r.right, k.r.bottom, 0xFF9C88FF, 0xFF5B3DF5, Shader.TileMode.CLAMP));
                c.drawRoundRect(k.r, rad, rad, accent);
                if (pressed) c.drawRoundRect(k.r, rad, rad, pressFill);
                return;
            }
            boolean lit = k.type == SHIFT && shift > 0;
            int topC = special ? 0x14FFFFFF : 0x26FFFFFF, botC = special ? 0x08FFFFFF : 0x10FFFFFF;
            if (lit) { topC = shift == 2 ? 0xFF8CC3FF : 0x66FFFFFF; botC = shift == 2 ? 0xFF2F7BFF : 0x33FFFFFF; }
            keyFill.setShader(new LinearGradient(0, k.r.top, 0, k.r.bottom, topC, botC, Shader.TileMode.CLAMP));
            c.drawRoundRect(k.r, rad, rad, keyFill);
            c.drawRoundRect(k.r, rad, rad, keyLine);
            if (pressed) c.drawRoundRect(k.r, rad, rad, pressFill);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawRect(0, 0, w, h, bg);
            c.drawRect(0, 0, w, h, glow);
            drawBar(c);
            for (List<Key> row : rows) for (Key k : row) {
                boolean pressed = down.indexOfValue(k) >= 0;
                keyPaint(k, c, pressed);
                drawLabel(k, c);
            }
            if (bubbleKey != null && bubbleKey.type == CHAR) drawBubble(c, bubbleKey);
        }

        private void drawBar(Canvas c) {
            // paste
            float cx = pasteBtn.centerX(), cy = pasteBtn.centerY(), s = 7 * dp;
            Path p = new Path();
            p.addRoundRect(new RectF(cx - s, cy - s + 2 * dp, cx + s, cy + s + 2 * dp), 2.5f * dp, 2.5f * dp, Path.Direction.CW);
            c.drawPath(p, icon);
            c.drawRoundRect(new RectF(cx - 3.5f * dp, cy - s - 1 * dp, cx + 3.5f * dp, cy - s + 3 * dp), 1.5f * dp, 1.5f * dp, icon);
            // brand
            text.setTextSize(13 * dp); text.setColor(0x80FFFFFF);
            c.drawText("SlideOS", getWidth() / 2f, barH / 2 + 4.5f * dp, text);
            text.setColor(0xFFFFFFFF);
            // switch keyboard (keyboard outline)
            cx = pickBtn.centerX(); cy = pickBtn.centerY();
            c.drawRoundRect(new RectF(cx - 10 * dp, cy - 6.5f * dp, cx + 10 * dp, cy + 6.5f * dp), 2.5f * dp, 2.5f * dp, icon);
            for (int i = -1; i <= 1; i++) c.drawPoint(cx + i * 5 * dp, cy - 2 * dp, icon);
            c.drawLine(cx - 5 * dp, cy + 2.5f * dp, cx + 5 * dp, cy + 2.5f * dp, icon);
            // hide (chevron down)
            cx = hideBtn.centerX(); cy = hideBtn.centerY();
            Path v = new Path();
            v.moveTo(cx - 7 * dp, cy - 3 * dp); v.lineTo(cx, cy + 4 * dp); v.lineTo(cx + 7 * dp, cy - 3 * dp);
            c.drawPath(v, icon);
        }

        private void drawLabel(Key k, Canvas c) {
            float cx = k.r.centerX(), cy = k.r.centerY();
            switch (k.type) {
                case CHAR: {
                    String l = k.label;
                    if (LETTERS.equals(mode) && shift > 0 && l.length() == 1 && Character.isLetter(l.charAt(0))) l = l.toUpperCase();
                    boolean emoji = EMOJI.equals(mode) && !",".equals(l) && !".".equals(l);
                    text.setTextSize((emoji ? 26 : 23) * dp);
                    c.drawText(l, cx, cy + text.getTextSize() * 0.36f, text);
                    if (k.alt != null && LETTERS.equals(mode) && k.r.top < barH + rowH) c.drawText(k.alt, k.r.right - 8 * dp, k.r.top + 13 * dp, small);
                    break;
                }
                case MODE: {
                    text.setTextSize(("☺".equals(k.label) ? 21 : 15) * dp);
                    c.drawText(k.label, cx, cy + text.getTextSize() * 0.36f, text);
                    break;
                }
                case SPACE: {
                    small.setTextSize(12 * dp);
                    c.drawText("SlideOS", cx, cy + 4 * dp, small);
                    small.setTextSize(10 * dp);
                    break;
                }
                case SHIFT: {
                    Path p = new Path();
                    float s = 8 * dp;
                    p.moveTo(cx, cy - s); p.lineTo(cx + s, cy); p.lineTo(cx + s * 0.45f, cy); p.lineTo(cx + s * 0.45f, cy + s * 0.8f);
                    p.lineTo(cx - s * 0.45f, cy + s * 0.8f); p.lineTo(cx - s * 0.45f, cy); p.lineTo(cx - s, cy); p.close();
                    Paint ip = icon;
                    if (shift > 0) { ip = new Paint(icon); ip.setStyle(Paint.Style.FILL_AND_STROKE); }
                    c.drawPath(p, ip);
                    if (shift == 2) c.drawLine(cx - s * 0.45f, cy + s * 1.2f, cx + s * 0.45f, cy + s * 1.2f, icon);
                    break;
                }
                case DEL: {
                    float s = 8 * dp;
                    Path p = new Path();
                    p.moveTo(cx - s * 1.5f, cy); p.lineTo(cx - s * 0.7f, cy - s); p.lineTo(cx + s * 1.3f, cy - s);
                    p.lineTo(cx + s * 1.3f, cy + s); p.lineTo(cx - s * 0.7f, cy + s); p.close();
                    c.drawPath(p, icon);
                    c.drawLine(cx - s * 0.1f, cy - s * 0.4f, cx + s * 0.7f, cy + s * 0.4f, icon);
                    c.drawLine(cx + s * 0.7f, cy - s * 0.4f, cx - s * 0.1f, cy + s * 0.4f, icon);
                    break;
                }
                case ENTER: {
                    if (enterLabel != null) {
                        text.setTextSize(15 * dp);
                        c.drawText(enterLabel, cx, cy + 5.5f * dp, text);
                    } else if (enterIcon == 1) {
                        c.drawCircle(cx - 2 * dp, cy - 2 * dp, 6 * dp, icon);
                        c.drawLine(cx + 2.5f * dp, cy + 2.5f * dp, cx + 7 * dp, cy + 7 * dp, icon);
                    } else {
                        Path p = new Path();
                        p.moveTo(cx + 7 * dp, cy - 7 * dp); p.lineTo(cx + 7 * dp, cy + 2 * dp); p.lineTo(cx - 7 * dp, cy + 2 * dp);
                        p.moveTo(cx - 3 * dp, cy - 2 * dp); p.lineTo(cx - 7 * dp, cy + 2 * dp); p.lineTo(cx - 3 * dp, cy + 6 * dp);
                        c.drawPath(p, icon);
                    }
                    break;
                }
            }
        }

        private void drawBubble(Canvas c, Key k) {
            float bw = Math.max(k.r.width() * 1.25f, 48 * dp), bh = rowH * 1.15f;
            float cx = k.r.centerX();
            cx = Math.max(bw / 2 + 2 * dp, Math.min(getWidth() - bw / 2 - 2 * dp, cx));
            RectF b = new RectF(cx - bw / 2, k.r.top - bh - 4 * dp, cx + bw / 2, k.r.top - 4 * dp);
            if (b.top < 0) return;
            c.drawRoundRect(b, 14 * dp, 14 * dp, bubble);
            String l = held && k.alt != null ? k.alt : k.label;
            if (LETTERS.equals(mode) && shift > 0 && l.length() == 1 && Character.isLetter(l.charAt(0))) l = l.toUpperCase();
            c.drawText(l, b.centerX(), b.centerY() + 10 * dp, bubbleText);
        }

        Key keyAt(float x, float y) {
            Key best = null; float bestD = Float.MAX_VALUE;
            for (List<Key> row : rows) for (Key k : row) {
                if (y < k.r.top - gap / 2 - 1 || y > k.r.bottom + gap / 2 + 1) continue;
                if (k.r.contains(x, y)) return k;
                float d = Math.abs(k.r.centerX() - x);
                if (d < bestD) { bestD = d; best = k; }
            }
            return best;
        }

        final Runnable longPress = new Runnable() { @Override public void run() {
            Key k = holdKey;
            if (k == null) return;
            held = true;
            if (k.type == DEL) { delete(); ui.postDelayed(repeat, 55); return; }
            if (k.type == SPACE && !dragging) { pickKeyboard(); cancelHold(); return; }
            if (k.type == CHAR && k.alt != null) { haptic(); invalidate(); }
        }};
        final Runnable repeat = new Runnable() { @Override public void run() {
            if (holdKey == null || holdKey.type != DEL) return;
            delete();
            ui.postDelayed(this, 55);
        }};

        void cancelHold() { ui.removeCallbacks(longPress); ui.removeCallbacks(repeat); holdKey = null; holdId = -1; held = false; dragging = false; }

        void haptic() { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked(), idx = e.getActionIndex(), id = e.getPointerId(idx);
            float x = e.getX(idx), y = e.getY(idx);
            switch (a) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    if (y < barH) {
                        if (a == MotionEvent.ACTION_DOWN) {
                            if (pasteBtn.contains(x, y)) { haptic(); paste(); }
                            else if (pickBtn.contains(x, y)) { haptic(); pickKeyboard(); }
                            else if (hideBtn.contains(x, y)) { haptic(); requestHideSelf(0); }
                        }
                        return true;
                    }
                    // A new finger finishes any key still held by another finger (fast typing).
                    if (a == MotionEvent.ACTION_POINTER_DOWN) {
                        for (int i = 0; i < down.size(); i++) {
                            Key k = down.valueAt(i);
                            if (k == holdKey && k.type != DEL && k.type != SHIFT) { fire(k, false); down.removeAt(i); i--; }
                        }
                        cancelHold();
                    }
                    Key k = keyAt(x, y);
                    if (k == null) return true;
                    down.put(id, k);
                    haptic();
                    cancelHold();
                    holdKey = k; holdId = id; holdX = x; lastCursorX = x;
                    bubbleKey = k;
                    if (k.type == DEL) { delete(); ui.postDelayed(longPress, 380); }
                    else ui.postDelayed(longPress, k.type == SPACE ? 550 : 420);
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (holdKey != null && holdKey.type == SPACE) {
                        int pi = e.findPointerIndex(holdId);
                        if (pi >= 0) {
                            float px = e.getX(pi);
                            if (!dragging && Math.abs(px - holdX) > 14 * dp) { dragging = true; ui.removeCallbacks(longPress); lastCursorX = px; }
                            if (dragging) {
                                int steps = (int) ((px - lastCursorX) / (11 * dp));
                                if (steps != 0) { moveCursor(steps); lastCursorX += steps * 11 * dp; haptic(); }
                            }
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP: {
                    Key k = down.get(id);
                    down.remove(id);
                    if (k != null) {
                        boolean wasHeld = id == holdId && held, wasDrag = id == holdId && dragging;
                        if (id == holdId) cancelHold();
                        if (!wasDrag) fire(k, wasHeld);
                    }
                    if (down.size() == 0) bubbleKey = null;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: {
                    down.clear(); cancelHold(); bubbleKey = null; invalidate();
                    return true;
                }
            }
            return true;
        }

        void fire(Key k, boolean held) {
            switch (k.type) {
                case CHAR: type(held && k.alt != null ? k.alt : k.label); break;
                case SPACE: if (!held) space(); break;
                case DEL: break; // already deleted on press / repeat
                case ENTER: enter(); break;
                case SHIFT: shiftTap(); break;
                case MODE: setMode(k.target); break;
            }
        }
    }
}
