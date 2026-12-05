package com.example.chatclient;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class ChatActivity extends AppCompatActivity {

    private volatile Socket socket;
    private volatile PrintWriter out;
    private final ExecutorService sendPool = Executors.newSingleThreadExecutor();
    private volatile boolean leaving = false;

    private String name, ip;
    private int port;
    private TextView tvMessages;
    private ScrollView scrollView;
    private EditText etMessage;
    private Button btnSend;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        name = getIntent().getStringExtra("CLIENT_NAME");
        ip = getIntent().getStringExtra("SERVER_IP");
        port = getIntent().getIntExtra("SERVER_PORT", 6100);

        TextView tvHello = findViewById(R.id.tvHello);
        tvMessages = findViewById(R.id.tvMessages);
        scrollView = findViewById(R.id.scrollView);
        etMessage = findViewById(R.id.etMessage);
        btnSend = findViewById(R.id.btnSend);
        Button btnLeave = findViewById(R.id.btnLeave);

        tvHello.setText("Hi! " + name);
        btnSend.setEnabled(false);

        btnSend.setOnClickListener(v -> {
            String msg = etMessage.getText().toString().trim();
            if (msg.isEmpty()) return;
            PrintWriter w = out;
            if (w == null) {
                Toast.makeText(this, "尚未連線", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                sendPool.execute(() -> w.println(msg));
            } catch (RejectedExecutionException ignored) {}
            etMessage.setText("");
        });

        btnLeave.setOnClickListener(v -> finish());

        connect();
    }

    private void connect() {
        new Thread(() -> {
            try {
                Socket s = new Socket();
                socket = s;
                s.connect(new InetSocketAddress(ip, port), 5000);

                out = new PrintWriter(
                        new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
                out.println(name);

                appendMessage("Hi! " + name);
                runOnUiThread(() -> btnSend.setEnabled(true));

                BufferedReader in = new BufferedReader(
                        new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = in.readLine()) != null) {
                    appendMessage(line);
                }
                if (!leaving) appendMessage("(與 Server 的連線已中斷)");
            } catch (IOException e) {
                if (!leaving) appendMessage("連線失敗或中斷：" + e.getMessage());
            } finally {
                runOnUiThread(() -> btnSend.setEnabled(false));
            }
        }).start();
    }

    private void appendMessage(String text) {
        runOnUiThread(() -> {
            tvMessages.append(text + "\n");
            scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void closeConnection() {
        if (leaving) return;
        leaving = true;
        try {
            sendPool.execute(() -> {
                try { if (socket != null) socket.close(); } catch (IOException ignored) {}
            });
        } catch (RejectedExecutionException ignored) {}
        sendPool.shutdown();
    }

    @Override
    protected void onDestroy() {
        closeConnection();
        super.onDestroy();
    }
}
