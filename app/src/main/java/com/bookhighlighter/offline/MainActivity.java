package com.bookhighlighter.offline;

import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("Book Highlighter");
        tv.setTextSize(20f);
        tv.setPadding(40, 40, 40, 40);
        setContentView(tv);
    }
}
