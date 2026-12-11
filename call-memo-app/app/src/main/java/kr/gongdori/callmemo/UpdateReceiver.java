package kr.gongdori.callmemo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** 설치 결과를 받아요. 폰이 확인을 원하면 "업데이트" 창을 띄워요. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @SuppressWarnings("deprecation")
            Intent ask = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) {
                ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    ctx.startActivity(ask);
                } catch (Exception ignored) {
                }
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            Updater.toast(ctx, "업데이트 설치가 안 됐어요. 앱에서 다시 눌러 주세요.");
        }
    }
}
