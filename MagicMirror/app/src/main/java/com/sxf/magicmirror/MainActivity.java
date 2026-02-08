package com.sxf.magicmirror;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout; // 新增
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import org.eclipse.paho.android.service.MqttAndroidClient;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;

import java.io.UnsupportedEncodingException;

public class MainActivity extends AppCompatActivity implements View.OnClickListener {
    private EditText editTextAdd;
    private TextView textViewLog;
    private Button buttonClearTextView;
    private Button buttonAdd;
    private Button buttonFlush;
    private Button buttonFinish;
    private Button buttonDashboard;
    private Spinner spinnerItems;
    private String SpItemSelected = null;
    ArrayAdapter<String> adapter;

    private MqttAndroidClient client;
    private final String TAG = "MainActivity";
    private PahoMqttClient pahoMqttClient;

    private String MQTT_BROKER_URL = "";
    private final String CLIENT_ID = "Magic_App";
    private final String MQTT_CLIENT_UN = "";
    private final String MQTT_CLIENT_PW = "";
    private final String TOPIC_SUB = "/RaspberryPi/MagicMirror/AdrSub_MirPub/";
    private final String TOPIC_PUB = "/RaspberryPi/MagicMirror/AdrPub_MirSub/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        buttonAdd = (Button) findViewById(R.id.buttonAdd);
        buttonClearTextView = (Button) findViewById(R.id.buttonClearTextView);
        buttonFlush = (Button) findViewById(R.id.buttonFlush);
        buttonFinish = (Button) findViewById(R.id.buttonFinish);
        editTextAdd = (EditText) findViewById(R.id.editTextAdd);
        textViewLog = (TextView) findViewById(R.id.textViewLog);
        spinnerItems = (Spinner) findViewById(R.id.spinnerItems);
        buttonDashboard = (Button) findViewById(R.id.button_dashboard);

        adapter = new ArrayAdapter<String>(this, R.layout.support_simple_spinner_dropdown_item);
        spinnerItems.setAdapter(adapter);
        textViewLog.setMovementMethod(ScrollingMovementMethod.getInstance());

        buttonAdd.setOnClickListener(this);
        buttonClearTextView.setOnClickListener(this);
        buttonFlush.setOnClickListener(this);
        buttonFinish.setOnClickListener(this);
        buttonDashboard.setOnClickListener(this);

        buttonDashboard.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showIpDialog(); // 长按修改双地址
                return true;
            }
        });

        pahoMqttClient = new PahoMqttClient();

        String savedMqtt = getSavedMqttIp();
        if (savedMqtt.isEmpty()) {
            showIpDialog();
        } else {
            startMqttConnect(savedMqtt);
        }
    }

    // --- 【核心修改】双输入框弹窗 ---
    private void showIpDialog() {
        // 创建一个容器来放两个输入框
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 10);

        // 输入框1：MQTT地址
        final EditText inputMqtt = new EditText(this);
        inputMqtt.setHint("1. MQTT地址 (如 17.tcp.cpolar.top:10940)");
        inputMqtt.setText(getSavedMqttIp());
        layout.addView(inputMqtt);

        // 输入框2：相册网页地址
        final EditText inputWeb = new EditText(this);
        inputWeb.setHint("2. 相册地址 (如 http://xyz.cpolar.cn)");
        inputWeb.setText(getSavedWebIp());
        layout.addView(inputWeb);

        new AlertDialog.Builder(this)
                .setTitle("设置远程地址 (分两条路)")
                .setView(layout)
                .setCancelable(false)
                .setPositiveButton("保存并连接", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String mqtt = inputMqtt.getText().toString().trim();
                        String web = inputWeb.getText().toString().trim();

                        if (!mqtt.isEmpty() && !web.isEmpty()) {
                            saveIps(mqtt, web); // 保存两个地址
                            startMqttConnect(mqtt); // 启动MQTT连接
                        } else {
                            Toast.makeText(MainActivity.this, "两个地址都不能为空", Toast.LENGTH_SHORT).show();
                            showIpDialog();
                        }
                    }
                })
                .show();
    }

    // --- 保存两个地址 ---
    private void saveIps(String mqtt, String web) {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = sp.edit();
        editor.putString("mqtt_ip", mqtt);
        editor.putString("web_ip", web);
        editor.apply();
    }

    // 读取 MQTT 地址
    private String getSavedMqttIp() {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        return sp.getString("mqtt_ip", "");
    }

    // 读取 Web 地址 (这个方法给 MainActivity 自己也留一份，虽然主要是 Dashboard 用)
    private String getSavedWebIp() {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        return sp.getString("web_ip", "");
    }

    // --- 连接逻辑 (只负责 MQTT) ---
    private void startMqttConnect(String ip) {
        String cleanAddr = ip.replace("tcp://", "").replace("http://", "").trim();

        // 智能判断端口
        if (cleanAddr.contains(":")) {
            MQTT_BROKER_URL = "tcp://" + cleanAddr;
        } else {
            MQTT_BROKER_URL = "tcp://" + cleanAddr + ":1883";
        }

        Toast.makeText(this, "正在连接控制服务...", Toast.LENGTH_SHORT).show();

        try {
            if (client != null) {
                try { client.disconnect(); } catch (Exception e) {}
                client = null;
            }

            client = pahoMqttClient.getMqttClient(
                    getApplicationContext(),
                    MQTT_BROKER_URL,
                    CLIENT_ID,
                    MQTT_CLIENT_UN,
                    MQTT_CLIENT_PW
            );

            mqttCallback();

            Intent intent = new Intent(MainActivity.this, MqttMessageService.class);
            intent.putExtra("MQTT_URL", MQTT_BROKER_URL);
            startService(intent);

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "连接失败", Toast.LENGTH_SHORT).show();
        }
    }

    protected void mqttCallback() {
        client.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean b, String s) {
                Log.i(TAG, "connectComplete");
                Toast.makeText(MainActivity.this, "控制服务连接成功！", Toast.LENGTH_SHORT).show();
                try {
                    pahoMqttClient.subscribe(client, TOPIC_SUB, 0);
                } catch (MqttException e) {
                    e.printStackTrace();
                }
            }

            @Override
            public void connectionLost(Throwable throwable) {
                Log.i(TAG, "connectionLost");
                Toast.makeText(MainActivity.this, "连接断开", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) throws Exception {
                if(topic.equals(TOPIC_SUB)) {
                    MqttMsgRevProcess(message.toString());
                } else {
                    Log.i(TAG, "Topic: " + topic + " Msg: " + message.toString());
                }
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken iMqttDeliveryToken) {
                Log.i(TAG, "deliveryComplete");
                Toast.makeText(MainActivity.this, "发送成功", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void MqttMsgRevProcess(String message){
        Log.i(TAG, "收到: " + message);
        try {
            JSONObject msgObj = JSON.parseObject(message);
            String source = msgObj.getString("source");
            char clearFlag = 1;

            if(source != null && source.equals("mirror")){
                JSONArray content = msgObj.getJSONArray("content");
                AddTextViewLog(msgObj.toString());

                if(content != null) {
                    for (Object o : content) {
                        JSONArray i = (JSONArray) o;
                        if(i.size() > 0) {
                            String title = i.getJSONObject(0).getString("title");
                            String msg = i.getJSONObject(0).getString("msg");
                            System.out.println("title:" + title);
                            System.out.println("msg:" + msg);
                            if (title != null && title.equals("setMirrorToDoItems")) {
                                if (clearFlag == 1) {
                                    adapter.clear();
                                    clearFlag = 0;
                                }
                                if (msg != null && !msg.isEmpty()) {
                                    adapter.add(msg);
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "消息解析错误", e);
        }
    }

    private void MqttMsgPubProcess(String title, String message){
        String inputText = String.format("{\"source\":\"app\", \"content\":[[{\"title\":\"%s\",\"msg\":\"%s\"}]]}",title,message);
        if(client != null && client.isConnected()){
            try {
                pahoMqttClient.publishMessage(client, inputText, 0, TOPIC_PUB);
            } catch (MqttException | UnsupportedEncodingException e) {
                e.printStackTrace();
            }
        } else {
            Toast.makeText(MainActivity.this, "未连接", Toast.LENGTH_SHORT).show();
        }
    }

    public void AddTextViewLog(String msg){
        textViewLog.append(String.format("%s\n\n",msg));
        int offset=textViewLog.getLineCount()*textViewLog.getLineHeight();
        if(offset>textViewLog.getHeight()){
            textViewLog.scrollTo(0,offset-textViewLog.getHeight());
        }
    }

    public void ClearTextViewLog(){
        if(textViewLog.getText() != null){
            textViewLog.setText(null);
            textViewLog.scrollTo(0,0);
            Toast.makeText(MainActivity.this, "清空成功！",Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onClick(View v) {
        switch (v.getId()){
            case R.id.buttonAdd:
                final String inputText = editTextAdd.getText().toString();
                if(!inputText.isEmpty()){
                    AlertDialog.Builder dialog = new AlertDialog.Builder(MainActivity.this);
                    dialog.setTitle("提示");
                    dialog.setMessage("确认添加？");
                    dialog.setPositiveButton("OK", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            editTextAdd.setText(null);
                            MqttMsgPubProcess("addMirrorToDoItem", inputText);
                        }
                    });
                    dialog.show();
                }
                break;

            case R.id.buttonClearTextView:
                ClearTextViewLog();
                break;

            case R.id.buttonFlush:
                MqttMsgPubProcess("getMirrorToDoItems", " ");
                break;

            case R.id.buttonFinish:
                if(spinnerItems.getSelectedItem()!=null){
                    SpItemSelected = spinnerItems.getSelectedItem().toString();
                    AlertDialog.Builder dialog = new AlertDialog.Builder(MainActivity.this);
                    dialog.setTitle("提示");
                    dialog.setMessage("确认已完成？");
                    dialog.setPositiveButton("OK", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            adapter.remove(SpItemSelected);
                            MqttMsgPubProcess("delMirrorToDoItem", SpItemSelected);
                            Toast.makeText(MainActivity.this, SpItemSelected, Toast.LENGTH_SHORT).show();
                        }
                    });
                    dialog.show();
                }
                break;
            case R.id.button_dashboard:
                System.out.println("button_dashboard");
                Intent intent = new Intent(MainActivity.this, DashboardActivity.class);
                startActivity(intent);
                break;
            default:
                break;
        }
    }
}