package com.example.chatclient;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class PaintActivity extends AppCompatActivity {
    static class Stroke {
        String userId, strokeId; int color; List<PointF> pts;
        public Stroke(String u, String s, int c, List<PointF> p) { userId=u; strokeId=s; color=c; pts=p; }
    }
    private volatile Socket socket;
    private volatile PrintWriter out;
    private final ExecutorService sendPool = Executors.newSingleThreadExecutor();
    private volatile boolean leaving = false;
    private String name, ip;
    private int port, myColor = 0;
    private boolean eraserMode = false;
    private PaintView paintView;
    private List<Stroke> allStrokes = new CopyOnWriteArrayList<>();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_paint);
        name = getIntent().getStringExtra("CLIENT_NAME");
        ip = getIntent().getStringExtra("SERVER_IP");
        port = getIntent().getIntExtra("SERVER_PORT", 6100);

        ((TextView)findViewById(R.id.tvHello)).setText("Hi! " + name);
        paintView = new PaintView(this);
        ((FrameLayout)findViewById(R.id.canvasContainer)).addView(paintView);

        findViewById(R.id.btnUndo).setOnClickListener(v -> sendCmd("UNDO"));
        Button btnErase = findViewById(R.id.btnErase);
        btnErase.setOnClickListener(v -> {
            eraserMode = !eraserMode;
            btnErase.setText(eraserMode ? "Draw" : "Erase");
        });
        findViewById(R.id.btnClearMine).setOnClickListener(v -> sendCmd("CLEAR_MINE"));
        findViewById(R.id.btnLeave).setOnClickListener(v -> finish());
        connect();
    }

    private void connect() {
        new Thread(() -> {
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(ip, port), 5000);
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                out.println("JOIN|" + name);

                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = in.readLine()) != null) {
                    String[] parts = line.split("\\|");
                    String cmd = parts[0];
                    if (cmd.equals("YOUR_ID")) { name = parts[1]; }
                    else if (cmd.equals("COLOR")) { myColor = Integer.parseInt(parts[1]); }
                    else if (cmd.equals("ADD") && parts.length >= 5) {
                        allStrokes.add(new Stroke(parts[1], parts[2], Integer.parseInt(parts[3]), parsePoints(parts[4])));
                        paintView.postInvalidate();
                    } else if (cmd.equals("REMOVE")) {
                        for (Stroke s : allStrokes) {
                            if (s.userId.equals(parts[1]) && s.strokeId.equals(parts[2])) {
                                allStrokes.remove(s);
                                break;
                            }
                        }
                        paintView.postInvalidate();
                    } else if (cmd.equals("REMOVE_USER")) {
                        for (Stroke s : allStrokes) {
                            if (s.userId.equals(parts[1])) {
                                allStrokes.remove(s);
                            }
                        }
                        paintView.postInvalidate();
                    } else if (cmd.equals("CLEAR_ALL")) {
                        allStrokes.clear(); paintView.postInvalidate();
                    } else if (cmd.equals("NOTICE")) {
                        runOnUiThread(() -> Toast.makeText(this, parts[1], Toast.LENGTH_SHORT).show());
                    } else if (cmd.equals("KICK")) {
                        leaving = true;
                        runOnUiThread(() -> {
                            if (!isFinishing()) {
                                new AlertDialog.Builder(PaintActivity.this)
                                    .setTitle("通知")
                                    .setMessage("您已被 Server 踢出連線。")
                                    .setCancelable(false)
                                    .setPositiveButton("確定", (dialog, which) -> finish())
                                    .show();
                            }
                        });
                    } else if (cmd.equals("SHUTDOWN")) {
                        leaving = true;
                        runOnUiThread(() -> {
                            if (!isFinishing()) {
                                new AlertDialog.Builder(PaintActivity.this)
                                    .setTitle("通知")
                                    .setMessage("Server 已關閉連線。")
                                    .setCancelable(false)
                                    .setPositiveButton("確定", (dialog, which) -> finish())
                                    .show();
                            }
                        });
                    }
                }
            } catch (IOException e) {
                if (!leaving) runOnUiThread(() -> Toast.makeText(this, "連線中斷", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void sendCmd(String cmd) {
        if (out != null) {
            try { sendPool.execute(() -> { if (out != null) out.println(cmd); }); } catch (RejectedExecutionException e) {}
        }
    }

    private void closeConnection() {
        if (leaving) return;
        leaving = true;
        try { sendPool.execute(() -> { try { if (socket != null) socket.close(); } catch (Exception e){} }); } catch(Exception e){}
        sendPool.shutdown();
    }
    @Override protected void onDestroy() { closeConnection(); super.onDestroy(); }

    static List<PointF> parsePoints(String str) {
        List<PointF> pts = new ArrayList<>();
        String[] pairs = str.split(";");
        for(String pair : pairs) {
            if(pair.isEmpty()) continue;
            String[] xy = pair.split(",");
            if(xy.length==2) pts.add(new PointF(Float.parseFloat(xy[0]), Float.parseFloat(xy[1])));
        }
        return pts;
    }

    class PaintView extends View {
        Paint paint = new Paint();
        List<PointF> tempPts = new ArrayList<>();
        public PaintView(Context c) { super(c); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(8f); paint.setStrokeJoin(Paint.Join.ROUND); paint.setStrokeCap(Paint.Cap.ROUND); }
        @Override protected void onDraw(Canvas canvas) {
            for (Stroke s : allStrokes) {
                paint.setColor(s.color); drawPath(canvas, s.pts);
            }
            if (!tempPts.isEmpty()) {
                paint.setColor(myColor); drawPath(canvas, tempPts);
            }
        }
        private void drawPath(Canvas canvas, List<PointF> pts) {
            if (pts.isEmpty()) return;
            Path path = new Path();
            for (int i=0; i<pts.size(); i++) {
                float x = pts.get(i).x * getWidth(), y = pts.get(i).y * getHeight();
                if (i==0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            canvas.drawPath(path, paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (myColor == 0) return true;
            float nx = event.getX() / getWidth(), ny = event.getY() / getHeight();
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                if (eraserMode) eraseStroke(nx, ny);
                else { tempPts.clear(); tempPts.add(new PointF(nx, ny)); }
            } else if (event.getAction() == MotionEvent.ACTION_MOVE && !eraserMode) {
                tempPts.add(new PointF(nx, ny)); invalidate();
            } else if (event.getAction() == MotionEvent.ACTION_UP && !eraserMode && !tempPts.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for(PointF p : tempPts) sb.append(p.x).append(",").append(p.y).append(";");
                sendCmd("STROKE|" + UUID.randomUUID().toString() + "|" + sb.toString());
                tempPts.clear(); invalidate();
            }
            return true;
        }
        private void eraseStroke(float x, float y) {
            Stroke target = null; float minDist = 0.05f;
            for (Stroke s : allStrokes) {
                if (s.userId.equals(name)) {
                    for (PointF p : s.pts) {
                        float dist = (float) Math.hypot(p.x - x, p.y - y);
                        if (dist < minDist) { minDist = dist; target = s; }
                    }
                }
            }
            if (target != null) sendCmd("ERASE|" + target.strokeId);
        }
    }
}