package kr.gongdori.bikemode;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** 홈 화면에 꺼내 둔 원클릭 버튼을 누르면 여기로 와요. 화면 없이 바로 실행하고 닫혀요. */
public class RunActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int slot = getIntent().getIntExtra("slot", -1);
        if (slot < 0 || Store.macro(this, slot).isEmpty()) {
            Toast.makeText(this, "이 버튼의 내용이 지워졌어요. 자전거 모드에서 다시 만들어 주세요.", Toast.LENGTH_LONG).show();
        } else if (MacroService.me == null) {
            Toast.makeText(this, "접근성에서 ‘자전거 모드 원클릭 주문’이 꺼져 있어요. 켜 주세요.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            MacroService.me.play(slot);
        }
        finish();
    }
}
