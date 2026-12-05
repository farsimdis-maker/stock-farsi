package dz.farsi.photohide;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Watches WhatsApp and Viber and draws a grey circle over every profile picture. */
public class HideService extends AccessibilityService {

    private static final Set<String> APPS = new HashSet<>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b", "com.viber.voip"));

    /** Words in a view id that mean "this is a person's picture". */
    private static final String[] PHOTO_WORDS = {
            "photo", "avatar", "picture", "profile", "contact_image", "contact_icon",
            "participant_icon", "participant_image", "group_icon"};

    /** Words that mean "this is a button, not a person". */
    private static final String[] SKIP_WORDS = {
            "emoji", "attach", "camera", "send", "voice", "mic", "back", "menu", "search",
            "sticker", "gif", "call", "video", "more", "close", "keyboard", "settings",
            "navigate", "share", "forward", "reply"};

    private static final int MAX_NODES = 4000;

    /** Set by the main screen when the user asks for a Viber report. */
    static volatile boolean wantReport = false;
    static volatile String lastReport = null;

    private WindowManager wm;
    private CoverView cover;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean scanQueued = false;

    private final Runnable quickScan = () -> { scanQueued = false; scan(); };
    private final Runnable settleScan = this::scan;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        wm = getSystemService(WindowManager.class);
        cover = new CoverView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        try {
            wm.addView(cover, lp);
        } catch (Exception e) {
            cover = null;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (cover == null) return;
        if (!scanQueued) {
            scanQueued = true;
            handler.postDelayed(quickScan, 16);
        }
        // One more scan after things stop moving (end of scroll or animation).
        handler.removeCallbacks(settleScan);
        handler.postDelayed(settleScan, 250);
    }

    private void scan() {
        if (cover == null) return;
        List<Rect> found = new ArrayList<>();
        List<Rect> lists = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            for (AccessibilityWindowInfo w : windows) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo root = w.getRoot();
                if (root == null) continue;
                CharSequence pkg = root.getPackageName();
                if (pkg == null || !APPS.contains(pkg.toString())) continue;
                collect(root, found, lists);
                if (wantReport && pkg.toString().equals("com.viber.voip")) {
                    lastReport = report(root); // keeps the newest screen until copied
                }
            }
        } catch (Exception ignored) {
            // A window closed while we were reading it; the next event will fix it.
        }
        cover.setCovers(buildCircles(found, lists), buildBars(found, lists));
    }

    /** Lists that had a bar last time keep it, so the bar never blinks while scrolling. */
    private final List<Rect> lastBarLists = new ArrayList<>();

    private boolean isBarList(Rect list, List<Rect> lists) {
        if (list == null) return false;
        int n = 0;
        for (Rect l : lists) if (list.equals(l)) n++;
        return n >= 2 || lastBarLists.contains(list);
    }

    private List<Rect> buildCircles(List<Rect> pics, List<Rect> lists) {
        List<Rect> out = new ArrayList<>();
        for (int i = 0; i < pics.size(); i++) {
            if (!isBarList(lists.get(i), lists)) out.add(pics.get(i));
        }
        return out;
    }

    /** One fixed bar per list: covers the whole picture column, from the top to the bottom of the list. */
    private List<Rect> buildBars(List<Rect> pics, List<Rect> lists) {
        float dp = getResources().getDisplayMetrics().density;
        int pad = Math.round(4 * dp);
        List<Rect> listKeys = new ArrayList<>();
        List<Rect> bars = new ArrayList<>();
        for (int i = 0; i < pics.size(); i++) {
            Rect list = lists.get(i);
            if (!isBarList(list, lists)) continue;
            Rect p = pics.get(i);
            int k = listKeys.indexOf(list);
            if (k < 0) {
                listKeys.add(list);
                bars.add(new Rect(p.left - pad, list.top, p.right + pad, list.bottom));
            } else {
                Rect b = bars.get(k);
                b.left = Math.min(b.left, p.left - pad);
                b.right = Math.max(b.right, p.right + pad);
            }
        }
        lastBarLists.clear();
        lastBarLists.addAll(listKeys);
        return bars;
    }

    /** Finds pictures. For each one, also notes the scrolling list it sits in (or null). */
    private void collect(AccessibilityNodeInfo root, List<Rect> out, List<Rect> outLists) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        float dp = getResources().getDisplayMetrics().density;
        ArrayDeque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        ArrayDeque<Rect> listStack = new ArrayDeque<>();
        Rect none = new Rect();
        stack.push(root);
        listStack.push(none);
        int count = 0;
        while (!stack.isEmpty() && count < MAX_NODES) {
            AccessibilityNodeInfo n = stack.pop();
            Rect list = listStack.pop();
            count++;
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (isPersonPicture(n, r, screenW, dp)) {
                out.add(r);
                outLists.add(list == none ? null : list);
                continue; // no need to look inside a picture
            }
            String cls = lower(n.getClassName());
            Rect childList = list;
            if (n.isScrollable() || cls.contains("recyclerview") || cls.contains("listview")) {
                childList = r;
            }
            for (int i = n.getChildCount() - 1; i >= 0; i--) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) { stack.push(c); listStack.push(childList); }
            }
        }
    }

    /** Layout only (view types, ids, sizes) — no names, no messages. */
    private String report(AccessibilityNodeInfo root) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        float dp = getResources().getDisplayMetrics().density;
        StringBuilder sb = new StringBuilder("HidePhotos Viber report\n");
        ArrayDeque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        stack.push(root); depths.push(0);
        int lines = 0;
        while (!stack.isEmpty() && lines < 400) {
            AccessibilityNodeInfo n = stack.pop();
            int d = depths.pop();
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            String cls = n.getClassName() == null ? "?" : n.getClassName().toString();
            cls = cls.substring(cls.lastIndexOf('.') + 1);
            String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName();
            id = id.replace("com.viber.voip:id/", "");
            sb.append(d).append(' ').append(cls).append(' ').append(id)
              .append(' ').append(Math.round(r.width() / dp)).append('x').append(Math.round(r.height() / dp))
              .append('@').append(Math.round(r.left / dp)).append(',').append(Math.round(r.top / dp))
              .append(n.isVisibleToUser() ? "" : " hidden")
              .append(n.getContentDescription() != null ? " desc" : "")
              .append(isPersonPicture(n, r, screenW, dp) ? " COVERED" : "")
              .append('\n');
            lines++;
            for (int i = n.getChildCount() - 1; i >= 0; i--) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) { stack.push(c); depths.push(d + 1); }
            }
        }
        return sb.toString();
    }

    private static boolean isPersonPicture(AccessibilityNodeInfo n, Rect r, int screenW, float dp) {
        if (!n.isVisibleToUser()) return false;
        int w = r.width(), h = r.height();
        if (w < 16 * dp || h < 16 * dp) return false;

        String id = lower(n.getViewIdResourceName());
        int slash = id.indexOf(":id/");
        if (slash >= 0) id = id.substring(slash + 4);
        String desc = lower(n.getContentDescription());
        String cls = lower(n.getClassName());

        if (hasWord(id, SKIP_WORDS) && !hasWord(id, PHOTO_WORDS)) return false;
        if (hasWholeWord(desc, SKIP_WORDS)) return false;

        // 1) The app itself names this view as a photo / avatar / picture.
        if (hasWord(id, PHOTO_WORDS)) return true;

        // 2) A round-ish picture of normal avatar size on the left side of a list row.
        boolean image = cls.contains("image") || cls.contains("avatar") || cls.contains("photo");
        if (!image) return false;
        float ratio = (float) w / h;
        boolean square = ratio > 0.85f && ratio < 1.18f;
        boolean avatarSize = w >= 24 * dp && w <= 80 * dp;
        boolean onLeft = r.left < screenW * 0.3f;
        return square && avatarSize && onLeft;
    }

    private static boolean hasWord(String text, String[] words) {
        if (text.isEmpty()) return false;
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    /** Like hasWord, but "mic" does not match inside a name such as "Michel". */
    private static boolean hasWholeWord(String text, String[] words) {
        if (text.isEmpty()) return false;
        for (String part : text.split("[^\\p{L}]+")) {
            for (String w : words) if (part.equals(w)) return true;
        }
        return false;
    }

    private static String lower(CharSequence s) {
        return s == null ? "" : s.toString().toLowerCase(Locale.ROOT);
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (cover != null && wm != null) {
            try { wm.removeView(cover); } catch (Exception ignored) { }
        }
        cover = null;
        super.onDestroy();
    }
}
