package com.tonciz.adbpad.focus;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class FocusService extends AccessibilityService {
    private static final int LIMIT = 1200;
    private static final int LEASE_MS = 20000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Frame frame;
    private long lastContact, previewUntil;
    private int sequence;
    private String previous = "";
    private JSONObject current;
    private boolean hasRoot;
    private final JSONArray history = new JSONArray();
    private final Runnable tick = new Runnable() {
        public void run() {
            if (frame == null) return;
            if (SystemClock.elapsedRealtime() - lastContact > LEASE_MS) {
                close();
                disableSelf();
                return;
            }
            refresh();
            main.postDelayed(this, 350);
        }
    };

    @Override protected void onServiceConnected() {
        close();
        lastContact = SystemClock.elapsedRealtime();
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.setTitle("QA-Adbpad Focus");
        if (android.os.Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        frame = new Frame(this);
        try {
            getSystemService(WindowManager.class).addView(frame, p);
            main.post(tick);
        } catch (RuntimeException denied) {
            frame = null;
            disableSelf();
        }
    }

    private void close() {
        main.removeCallbacksAndMessages(null);
        if (frame != null && frame.getParent() != null) {
            getSystemService(WindowManager.class).removeViewImmediate(frame);
        }
        frame = null;
        current = null;
        previous = "";
        previewUntil = 0;
        while (history.length() > 0) history.remove(0);
    }

    @Override public void onDestroy() { close(); super.onDestroy(); }
    @Override public void onInterrupt() { if (frame != null) frame.show(null, false); }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (frame == null || getPackageName().contentEquals(String.valueOf(event.getPackageName()))) return;
        main.removeCallbacks(tick);
        main.post(tick);
    }

    private static String text(CharSequence s) {
        return s == null ? "" : s.subSequence(0, Math.min(256, s.length())).toString();
    }

    private static Rect bounds(AccessibilityNodeInfo node) {
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        return r;
    }

    private static JSONObject describe(AccessibilityNodeInfo n) throws JSONException {
        Rect r = bounds(n);
        boolean secret = n.isPassword();
        return new JSONObject()
            .put("pkg", text(n.getPackageName())).put("role", text(n.getClassName()))
            .put("id", text(n.getViewIdResourceName()))
            .put("text", secret ? "" : text(n.getText()))
            .put("description", secret ? "" : text(n.getContentDescription()))
            .put("hint", secret ? "" : text(n.getHintText()))
            .put("password", secret).put("visible", n.isVisibleToUser())
            .put("enabled", n.isEnabled()).put("clickable", n.isClickable())
            .put("focusable", n.isFocusable()).put("focused", n.isFocused())
            .put("accessibilityFocused", n.isAccessibilityFocused())
            .put("checkable", n.isCheckable()).put("checked", n.isChecked()).put("selected", n.isSelected())
            .put("left", r.left).put("top", r.top).put("right", r.right).put("bottom", r.bottom);
    }

    private AccessibilityNodeInfo activeRoot() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) return root;
        for (AccessibilityWindowInfo w : getWindows()) {
            try {
                if (root == null && w.isFocused() && w.getType() != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)
                    root = w.getRoot();
            } finally { w.recycle(); }
        }
        return root;
    }

    private void refresh() {
        if (frame == null) return;
        AccessibilityNodeInfo root = null, node = null;
        try {
            root = activeRoot();
            hasRoot = root != null;
            if (root != null) {
                node = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                if (node == null) node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            }
            if (node == null || !node.isVisibleToUser() || bounds(node).isEmpty()) {
                clearFocus();
                return;
            }
            JSONObject value = describe(node);
            String key = node.getWindowId() + ":" + node.hashCode() + ":" + signature(value)
                + ":" + node.isAccessibilityFocused();
            if (!key.equals(previous)) {
                previous = key;
                previewUntil = 0;
                current = value.put("time", System.currentTimeMillis()).put("sequence", ++sequence);
                if (history.length() >= 80) history.remove(0);
                history.put(current);
            } else {
                current = value.put("time", current.getLong("time")).put("sequence", sequence);
                history.put(history.length() - 1, current);
            }
            if (SystemClock.elapsedRealtime() >= previewUntil) frame.show(bounds(node), false);
        } catch (Exception stale) {
            clearFocus();
        } finally {
            if (node != null && node != root) node.recycle();
            if (root != null) root.recycle();
        }
    }

    private void clearFocus() {
        current = null;
        previous = "";
        if (SystemClock.elapsedRealtime() >= previewUntil) frame.show(null, false);
    }

    private boolean truncated;
    private void visit(AccessibilityNodeInfo n, int parent, int depth, JSONArray nodes) throws JSONException {
        if (depth > 64 || nodes.length() >= LIMIT) {
            truncated = true;
            return;
        }
        int index = nodes.length();
        nodes.put(describe(n).put("parent", parent).put("depth", depth));
        if (n.isPassword()) return;
        for (int i = 0; i < n.getChildCount(); i++) {
            if (nodes.length() >= LIMIT) { truncated = true; break; }
            AccessibilityNodeInfo child = n.getChild(i);
            if (child == null) continue;
            try { visit(child, index, depth + 1, nodes); }
            finally { child.recycle(); }
        }
    }

    @Override protected void dump(FileDescriptor fd, PrintWriter out, String[] args) {
        if (frame == null || args == null || args.length == 0) return;
        String action = args[0];
        if (!action.equals("qa-live") && !action.equals("qa-tree") && !action.equals("qa-mark") && !action.equals("qa-clear")) return;
        lastContact = SystemClock.elapsedRealtime();
        try {
            refresh();
            if (action.equals("qa-clear")) {
                while (history.length() > 0) history.remove(0);
                if (current != null) history.put(current);
            }
            JSONObject data = new JSONObject().put("width", frame.getWidth()).put("height", frame.getHeight())
                .put("attached", frame.isAttachedToWindow() && frame.isShown())
                .put("focus", current).put("history", history).put("hasRoot", hasRoot)
                .put("preview", SystemClock.elapsedRealtime() < previewUntil);
            if (action.equals("qa-tree") || action.equals("qa-mark")) {
                JSONArray nodes = new JSONArray();
                truncated = false;
                AccessibilityNodeInfo root = activeRoot();
                if (root != null) {
                    try { visit(root, -1, 0, nodes); }
                    finally { root.recycle(); }
                }
                data.put("nodes", nodes).put("truncated", truncated);
                if (action.equals("qa-mark") && args.length == 3) {
                    JSONObject item = nodes.getJSONObject(Integer.parseInt(args[1]));
                    Rect r = new Rect(item.getInt("left"), item.getInt("top"), item.getInt("right"), item.getInt("bottom"));
                    if (item.getBoolean("visible") && r.intersects(0, 0, frame.getWidth(), frame.getHeight())
                            && args[2].equals(signature(item))) {
                        previewUntil = lastContact + 2500;
                        frame.show(r, true);
                        data.put("marked", true).put("preview", true);
                    }
                }
            }
            out.println("QA_FOCUS_V1 " + data);
        } catch (Exception stale) {
            out.println("QA_FOCUS_ERROR");
        }
    }

    private static String signature(JSONObject item) throws JSONException {
        return Integer.toString((item.getString("pkg") + "|" + item.getString("id") + "|" +
            item.getString("role") + "|" + item.getString("text") + "|" + item.getString("description")).hashCode());
    }

    private static final class Frame extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect box = new Rect();
        private boolean preview;
        Frame(Context ctx) {
            super(ctx);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            setFocusable(false);
            stroke.setStyle(Paint.Style.STROKE);
        }

        void show(Rect r, boolean mark) {
            if (r == null) r = new Rect();
            int[] origin = new int[2];
            getLocationOnScreen(origin);
            r.offset(-origin[0], -origin[1]);
            if (box.equals(r) && preview == mark) return;
            box.set(r);
            preview = mark;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (box.isEmpty()) return;
            float w = Math.max(4f, Math.min(getWidth(), getHeight()) / 180f);
            float l = Math.max(w, box.left - w), t = Math.max(w, box.top - w);
            float r = Math.min(getWidth() - w, box.right + w), b = Math.min(getHeight() - w, box.bottom + w);
            if (r <= l || b <= t) return;
            stroke.setStrokeWidth(w * 1.8f);
            stroke.setColor(Color.BLACK);
            canvas.drawRoundRect(l, t, r, b, w, w, stroke);
            stroke.setStrokeWidth(w);
            stroke.setColor(preview ? 0xFFFFB300 : 0xFF76FF03);
            canvas.drawRoundRect(l, t, r, b, w, w, stroke);
        }
    }
}
