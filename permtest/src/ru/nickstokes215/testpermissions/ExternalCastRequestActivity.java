package ru.nickstokes215.testpermissions;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

import androidx.core.content.ContextCompat;

/**
 * Прозрачное окно входящего запроса. Каждый раз новый системный интент.
 * getMediaProjection здесь не вызывается.
 */
public final class ExternalCastRequestActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tr.attach(this);
        try {
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                throw new IllegalStateException(Tr.t("службы трансляции нет"));
            }
            startActivityForResult(manager.createScreenCaptureIntent(), 7);
        } catch (Throwable t) {
            ScreenCastService.noteError(ScreenCastService.describe(t), true);
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 7) {
            return;
        }
        try {
            if (resultCode == RESULT_OK && data != null) {
                Intent service = new Intent(this, ScreenCastService.class);
                service.putExtra("code", resultCode);
                service.putExtra("data", data);
                ContextCompat.startForegroundService(this, service);
            } else {
                ScreenCastService.noteError("Системный диалог трансляции закрыт без согласия.", false);
            }
        } catch (Throwable t) {
            ScreenCastService.noteError(ScreenCastService.describe(t), true);
        }
        finish();
    }
}
