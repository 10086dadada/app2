package com.sxf.magicmirror;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;

import org.eclipse.paho.android.service.MqttAndroidClient;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttMessage;

public class MqttMessageService extends Service {

    private static final String TAG = "MqttMessageService";
    private PahoMqttClient pahoMqttClient;
    private MqttAndroidClient mqttAndroidClient;

    // 给一个默认值，防止空指针
    private String MQTT_BROKER_URL = "tcp://127.0.0.1:1883";

    private final String CLIENT_ID = "MagicMirror_Service_BG";
    private final String MQTT_CLIENT_UN = "";
    private final String MQTT_CLIENT_PW = "";

    public MqttMessageService() {
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        pahoMqttClient = new PahoMqttClient();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand");

        // 接收 MainActivity 传过来的动态 IP
        if (intent != null) {
            String dynamicUrl = intent.getStringExtra("MQTT_URL");
            if (dynamicUrl != null && !dynamicUrl.isEmpty()) {
                Log.i(TAG, "Service收到新地址: " + dynamicUrl);

                // 如果地址变了，或者还没连接，才进行连接
                if (!dynamicUrl.equals(MQTT_BROKER_URL) || mqttAndroidClient == null || !mqttAndroidClient.isConnected()) {
                    this.MQTT_BROKER_URL = dynamicUrl;
                    initConnection();
                }
            }
        }

        return START_STICKY;
    }

    private void initConnection() {
        // 安全断开旧连接
        if (mqttAndroidClient != null) {
            try {
                if (mqttAndroidClient.isConnected()) {
                    mqttAndroidClient.disconnect();
                }
                mqttAndroidClient.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // 建立新连接
        try {
            mqttAndroidClient = pahoMqttClient.getMqttClient(
                    getApplicationContext(),
                    MQTT_BROKER_URL,
                    CLIENT_ID,
                    MQTT_CLIENT_UN,
                    MQTT_CLIENT_PW
            );

            mqttAndroidClient.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean b, String s) {
                    Log.i(TAG, "后台服务MQTT连接成功: " + s);
                }

                @Override
                public void connectionLost(Throwable throwable) {
                    Log.i(TAG, "后台服务MQTT连接断开");
                }

                @Override
                public void messageArrived(String s, MqttMessage mqttMessage) throws Exception {
                    if (mqttMessage != null) {
                        setMessageNotification(s, new String(mqttMessage.getPayload()));
                    }
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken iMqttDeliveryToken) {

                }
            });
        } catch (Exception e) {
            Log.e(TAG, "初始化连接失败", e);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        throw new UnsupportedOperationException("Not yet implemented");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "onDestroy");
        if (mqttAndroidClient != null) {
            try {
                mqttAndroidClient.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void setMessageNotification(@NonNull String topic, @NonNull String msg) {
        Log.i(TAG, "收到消息: " + msg);
    }
}
// 注意检查文件最末尾这里，必须有两个大括号 }}