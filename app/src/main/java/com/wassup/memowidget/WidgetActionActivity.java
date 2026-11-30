package com.wassup.memowidget;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/** 위젯 버튼(전화/완료/열기)을 처리하고 바로 닫히는 투명 화면. */
public class WidgetActionActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        String act = in.getStringExtra("act");
        String id = in.getStringExtra("id");
        List<Task> all = Store.load(this);
        Task t = Store.find(all, id);
        if (t != null && act != null) {
            switch (act) {
                case "call": {
                    String d = t.firstPhoneDigits();
                    // 전화 화면은 따로 띄워야, 다음에 위젯 버튼을 눌렀을 때 이 전화 화면이 다시 뜨지 않음
                    if (!d.isEmpty()) startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    break;
                }
                case "done": {
                    t.done = true;
                    t.doneAt = System.currentTimeMillis();
                    if (t.result.isEmpty()) t.result = "위젯에서 완료";
                    Store.save(this, all);
                    String label = t.label();
                    Toast.makeText(this, "완료 처리: " + label + " (앱의 완료 목록에서 되돌릴 수 있어요)",
                            Toast.LENGTH_SHORT).show();
                    break;
                }
                default: // "open" 또는 "note"
                    startActivity(new Intent(this, MainActivity.class)
                            .putExtra("focus", id)
                            .putExtra("addNote", "note".equals(act))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            }
        }
        finishAndRemoveTask();
        overridePendingTransition(0, 0);
    }
}
