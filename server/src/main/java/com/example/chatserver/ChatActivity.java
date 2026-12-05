package com.example.chatserver;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class ChatActivity extends AppCompatActivity {

    private static final String TAG = "ChatServer";
    private static final int PORT = 6100;

    private ServerSocket serverSocket;
    private final List<ClientHandler> clients = new CopyOnWriteArrayList<>();
    private final ExecutorService sendPool = Executors.newSingleThreadExecutor();
    private volatile boolean running = true;

    private String serverName;
    private TextView tvMessages;
    private ScrollView scrollView;
    private EditText etMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        serverName = getIntent().getStringExtra("SERVER_NAME");
        TextView tvHello = findViewById(R.id.tvHello);
        tvMessages = findViewById(R.id.tvMessages);
        scrollView = findViewById(R.id.scrollView);
        etMessage = findViewById(R.id.etMessage);
        Button btnSend = findViewById(R.id.btnSend);
        Button btnLeave = findViewById(R.id.btnLeave);

        tvHello.setText("Hi! " + serverName);

        btnSend.setOnClickListener(v -> {
            String msg = etMessage.getText().toString().trim();
            if (msg.isEmpty()) return;
            broadcast(serverName + ": " + msg);
            etMessage.setText("");
        });

        btnLeave.setOnClickListener(v -> finish());

        startServer();
    }

    private void startServer() {
        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                appendMessage("Server started.(" + getLocalIpAddress() + ":" + PORT + ")");

                while (running) {
                    Socket socket = serverSocket.accept();
                    ClientHandler handler = new ClientHandler(socket);
                    new Thread(handler).start();
                }
            } catch (IOException e) {
                if (running) appendMessage("Server error: " + e.getMessage());
            }
        }).start();
    }

    private void broadcast(String text) {
        appendMessage(text);
        for (ClientHandler c : clients) {
            c.send(text);
        }
    }

    private void appendMessage(String text) {
        runOnUiThread(() -> {
            tvMessages.append(text + "\n");
            scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
        });
    }

    private class ClientHandler implements Runnable {
        final Socket socket;
        final String ip;
        final int port;
        volatile PrintWriter out;
        String name;

        ClientHandler(Socket socket) {
            this.socket = socket;
            this.ip = socket.getInetAddress().getHostAddress();
            this.port = socket.getPort();
        }

        void send(String text) {
            try {
                sendPool.execute(() -> {
                    if (out != null) out.println(text);
                });
            } catch (RejectedExecutionException ignored) {
            }
        }

        @Override
        public void run() {
            try {
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

                name = in.readLine();
                if (name == null) return;

                clients.add(this);
                appendMessage(name + "(" + ip + ":" + port + ") Connected.");
                broadcast("Server: Welcome " + name + " join us.");

                String line;
                while ((line = in.readLine()) != null) {
                    broadcast(name + ": " + line);
                }
            } catch (IOException e) {
                Log.d(TAG, "client io: " + e.getMessage());
            } finally {
                boolean wasInRoom = clients.remove(this);
                try { socket.close(); } catch (IOException ignored) {}
                if (wasInRoom && running) {
                    broadcast("Server: " + name + " has left.");
                }
            }
        }
    }

    private void shutdownServer() {
        if (!running) return;
        running = false;
        final String bye = "Server: server closed. Please press 'Leave' button.";
        try {
            sendPool.execute(() -> {
                for (ClientHandler c : clients) {
                    if (c.out != null) c.out.println(bye);
                    try { c.socket.close(); } catch (IOException ignored) {}
                }
                clients.clear();
                try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
            });
        } catch (RejectedExecutionException ignored) {}
        sendPool.shutdown();
    }

    @Override
    protected void onDestroy() {
        shutdownServer();
        super.onDestroy();
    }

    public static String getLocalIpAddress() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
                 en.hasMoreElements(); ) {
                NetworkInterface intf = en.nextElement();
                for (Enumeration<InetAddress> addrs = intf.getInetAddresses();
                     addrs.hasMoreElements(); ) {
                    InetAddress addr = addrs.nextElement();
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (SocketException ex) {
            Log.e(TAG, ex.toString());
        }
        return "unknown";
    }
}
