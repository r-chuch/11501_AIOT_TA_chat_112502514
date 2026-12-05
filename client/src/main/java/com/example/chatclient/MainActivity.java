package com.example.chatclient;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText etName = findViewById(R.id.etName);
        EditText etIp = findViewById(R.id.etIp);
        EditText etPort = findViewById(R.id.etPort);
        Button btnConnectChat = findViewById(R.id.btnConnectChat);
        Button btnConnectPaint = findViewById(R.id.btnConnectPaint);

        btnConnectChat.setOnClickListener(v -> connectTo(etName, etIp, etPort, ChatActivity.class));
        btnConnectPaint.setOnClickListener(v -> connectTo(etName, etIp, etPort, PaintActivity.class));
    }

    private void connectTo(EditText etName, EditText etIp, EditText etPort, Class<?> targetClass) {
        String name = etName.getText().toString().trim();
        String ip = etIp.getText().toString().trim();
        String portStr = etPort.getText().toString().trim();

        if (name.isEmpty() || ip.isEmpty() || portStr.isEmpty()) {
            Toast.makeText(this, "名稱、IP、Port 都要填", Toast.LENGTH_SHORT).show();
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Port 必須是數字", Toast.LENGTH_SHORT).show();
            return;
        }
        if (port < 1024 || port > 65535) {
            Toast.makeText(this, "Port 範圍 1024~65535", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent it = new Intent(this, targetClass);
        it.putExtra("CLIENT_NAME", name);
        it.putExtra("SERVER_IP", ip);
        it.putExtra("SERVER_PORT", port);
        startActivity(it);
    }
}
