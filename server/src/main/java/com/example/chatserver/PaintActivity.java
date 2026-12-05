package com.example.chatserver;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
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
    private ServerSocket serverSocket;
    private final ExecutorService sendPool = Executors.newSingleThreadExecutor();
    private volatile boolean running = true;
    private String serverName;
    private PaintView paintView;
    private LinearLayout userListContainer;

    private Map<String, ClientHandler> clientsMap = new ConcurrentHashMap<>();
    private Map<String, List<Stroke>> strokesMap = new ConcurrentHashMap<>();
    private int[] colors = {Color.RED, Color.BLUE, 0xFF008000, 0xFFFF00FF, 0xFF00FFFF, 0xFFFFA500};
    private int colorIdx = 0;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_paint);
        serverName = getIntent().getStringExtra("SERVER_NAME");
        ((TextView)findViewById(R.id.tvHello)).setText("Server: " + serverName);

        paintView = new PaintView(this);
        ((FrameLayout)findViewById(R.id.canvasContainer)).addView(paintView);
        userListContainer = findViewById(R.id.userListContainer);

        findViewById(R.id.btnClearAll).setOnClickListener(v -> {
            strokesMap.values().forEach(List::clear);
            broadcast("CLEAR_ALL"); paintView.invalidate();
        });
        findViewById(R.id.btnLeave).setOnClickListener(v -> finish());
        startServer();
    }

    private void startServer() {
        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(6100);
                runOnUiThread(() -> Toast.makeText(this, "Started on " + ChatActivity.getLocalIpAddress(), Toast.LENGTH_LONG).show());
                while (running) {
                    Socket socket = serverSocket.accept();
                    new Thread(new ClientHandler(socket)).start();
                }
            } catch (IOException e) {}
        }).start();
    }

    private void broadcast(String text) {
        for (ClientHandler c : clientsMap.values()) c.send(text);
    }

    private void updateUserListUI() {
        runOnUiThread(() -> {
            userListContainer.removeAllViews();
            for (ClientHandler c : clientsMap.values()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                TextView tv = new TextView(this);
                tv.setText(c.userId + " (" + c.ip + ")");
                tv.setTextColor(c.color);
                tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                Button btnClear = new Button(this); btnClear.setText("Clear");
                btnClear.setOnClickListener(v -> { strokesMap.get(c.userId).clear(); broadcast("REMOVE_USER|" + c.userId); paintView.invalidate(); });
                Button btnKick = new Button(this); btnKick.setText("Kick");
                btnKick.setOnClickListener(v -> { 
                    strokesMap.get(c.userId).clear(); 
                    broadcast("REMOVE_USER|" + c.userId); 
                    paintView.invalidate();
                    c.send("KICK"); 
                    try { sendPool.execute(() -> { try { c.socket.close(); } catch (Exception e) {} }); } catch (Exception e) {}
                });
                row.addView(tv); row.addView(btnClear); row.addView(btnKick);
                userListContainer.addView(row);
            }
        });
    }

    class ClientHandler implements Runnable {
        final Socket socket; final String ip;
        volatile PrintWriter out;
        String userId; int color;
        ClientHandler(Socket s) { socket = s; ip = s.getInetAddress().getHostAddress(); }
        void send(String text) { try { sendPool.execute(() -> { if (out != null) out.println(text); }); } catch (RejectedExecutionException e) {} }
        @Override public void run() {
            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                String firstLine = in.readLine();
                if (firstLine != null && firstLine.startsWith("JOIN|")) {
                    userId = firstLine.substring(5);
                    if(clientsMap.containsKey(userId)) userId += "_" + new Random().nextInt(100);
                    color = colors[(colorIdx++) % colors.length];
                    clientsMap.put(userId, this);
                    strokesMap.putIfAbsent(userId, new CopyOnWriteArrayList<>());

                    send("YOUR_ID|" + userId);
                    send("COLOR|" + color);
                    for (List<Stroke> list : strokesMap.values()) {
                        for (Stroke s : list) send("ADD|" + s.userId + "|" + s.strokeId + "|" + s.color + "|" + pointsToString(s.pts));
                    }
                    broadcast("NOTICE|" + userId + " joined.");
                    updateUserListUI();

                    String line;
                    while ((line = in.readLine()) != null) {
                        String[] parts = line.split("\\|");
                        String cmd = parts[0];
                        if (cmd.equals("STROKE") && parts.length >= 3) {
                            String strokeId = parts[1];
                            List<PointF> pts = parsePoints(parts[2]);
                            strokesMap.get(userId).add(new Stroke(userId, strokeId, color, pts));
                            broadcast("ADD|" + userId + "|" + strokeId + "|" + color + "|" + parts[2]);
                            paintView.postInvalidate();
                        } else if (cmd.equals("UNDO")) {
                            List<Stroke> list = strokesMap.get(userId);
                            if (!list.isEmpty()) {
                                Stroke s = list.remove(list.size()-1);
                                broadcast("REMOVE|" + userId + "|" + s.strokeId);
                                paintView.postInvalidate();
                            }
                        } else if (cmd.equals("ERASE") && parts.length >= 2) {
                            String strokeId = parts[1];
                            List<Stroke> userStrokes = strokesMap.get(userId);
                            if (userStrokes != null) {
                                for (Stroke s : userStrokes) {
                                    if (s.strokeId.equals(strokeId)) {
                                        userStrokes.remove(s);
                                        break;
                                    }
                                }
                            }
                            broadcast("REMOVE|" + userId + "|" + strokeId);
                            paintView.postInvalidate();
                        } else if (cmd.equals("CLEAR_MINE")) {
                            List<Stroke> userStrokes = strokesMap.get(userId);
                            if (userStrokes != null) userStrokes.clear();
                            broadcast("REMOVE_USER|" + userId);
                            paintView.postInvalidate();
                        }
                    }
                }
            } catch (IOException e) {
            } finally {
                if (userId != null) {
                    ClientHandler currentHandler = clientsMap.get(userId);
                    if (currentHandler == this) {
                        clientsMap.remove(userId);
                        strokesMap.remove(userId);
                        if(running) {
                            broadcast("REMOVE_USER|" + userId);
                            broadcast("NOTICE|" + userId + " left.");
                            updateUserListUI();
                            paintView.postInvalidate();
                        }
                    }
                }
                try { socket.close(); } catch (IOException e) {}
            }
        }
    }

    private void shutdownServer() {
        if (!running) return;
        running = false;
        broadcast("SHUTDOWN");
        try { sendPool.execute(() -> {
            for (ClientHandler c : clientsMap.values()) try { c.socket.close(); } catch (Exception e) {}
            clientsMap.clear();
            try { if (serverSocket != null) serverSocket.close(); } catch (Exception e) {}
        }); } catch (Exception e) {}
        sendPool.shutdown();
    }
    @Override protected void onDestroy() { shutdownServer(); super.onDestroy(); }

    static String pointsToString(List<PointF> pts) {
        StringBuilder sb = new StringBuilder();
        for(PointF p : pts) sb.append(p.x).append(",").append(p.y).append(";");
        return sb.toString();
    }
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
        public PaintView(Context c) { super(c); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(8f); paint.setStrokeJoin(Paint.Join.ROUND); paint.setStrokeCap(Paint.Cap.ROUND); }
        @Override protected void onDraw(Canvas canvas) {
            for (List<Stroke> userStrokes : strokesMap.values()) {
                for (Stroke s : userStrokes) {
                    if (s.pts.isEmpty()) continue;
                    paint.setColor(s.color);
                    Path path = new Path();
                    for (int i=0; i<s.pts.size(); i++) {
                        float x = s.pts.get(i).x * getWidth(), y = s.pts.get(i).y * getHeight();
                        if (i==0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    canvas.drawPath(path, paint);
                }
            }
        }
    }
}