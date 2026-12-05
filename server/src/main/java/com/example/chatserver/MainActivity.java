package com.example.chatserver;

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

        EditText etServerName = findViewById(R.id.etServerName);
        Button btnStartChat = findViewById(R.id.btnStartChat);
        Button btnStartPaint = findViewById(R.id.btnStartPaint);

        btnStartChat.setOnClickListener(v -> {
            String name = etServerName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "請輸入 Server 名稱", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent it = new Intent(this, ChatActivity.class);
            it.putExtra("SERVER_NAME", name);
            startActivity(it);
        });

        btnStartPaint.setOnClickListener(v -> {
            String name = etServerName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "請輸入 Server 名稱", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent it = new Intent(this, PaintActivity.class);
            it.putExtra("SERVER_NAME", name);
            startActivity(it);
        });
    }
}
