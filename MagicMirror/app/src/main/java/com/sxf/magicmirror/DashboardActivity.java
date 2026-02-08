package com.sxf.magicmirror;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class DashboardActivity extends AppCompatActivity implements View.OnClickListener {

    private WebView webView_getimg;
    private Button button_getimg;
    private ImageView imageView_back;
    private WebSettings webSettings;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        webView_getimg = (WebView) findViewById(R.id.webView_getimg);
        button_getimg = (Button) findViewById(R.id.button_getimg);
        imageView_back = (ImageView) findViewById(R.id.imageView_back);

        button_getimg.setOnClickListener(this);
        imageView_back.setOnClickListener(this);

        webSettings = webView_getimg.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setUseWideViewPort(true);
        webSettings.setLoadWithOverviewMode(true);
        webSettings.setSupportZoom(true);
        webSettings.setBuiltInZoomControls(true);
        webSettings.setDisplayZoomControls(false);

        // --- 【核心修改】读取第二行保存的 Web 地址 ---
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);

        // 注意：这里读取的是 "web_ip"，不是之前的 "pi_ip" 了
        String savedWebUrl = sp.getString("web_ip", "");

        if (savedWebUrl.isEmpty()) {
            Toast.makeText(this, "请先在主页长按设置相册地址", Toast.LENGTH_SHORT).show();
        } else {
            // 拼接完整 URL
            // 如果用户填的是 cpolar 地址 (如 http://xyz.cpolar.cn)，我们补上 /MagicMirror
            String finalUrl;
            if (savedWebUrl.endsWith("/")) {
                finalUrl = savedWebUrl + "MagicMirror";
            } else {
                finalUrl = savedWebUrl + "/MagicMirror";
            }

            // 如果用户没加 http://，自动补上
            if (!finalUrl.startsWith("http")) {
                finalUrl = "http://" + finalUrl;
            }

            webView_getimg.loadUrl(finalUrl);
        }

        webView_getimg.setWebViewClient(new WebViewClient(){
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                view.loadUrl(url);
                return true;
            }
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                Toast.makeText(DashboardActivity.this, "网页加载失败，请检查地址", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    protected void onStop() {
        super.onStop();
    }

    @Override
    public void onClick(View v) {
        switch (v.getId()){
            case R.id.button_getimg:
                webView_getimg.reload();
                Toast.makeText(DashboardActivity.this, "正在刷新...", Toast.LENGTH_SHORT).show();
                break;
            case R.id.imageView_back:
                finish();
                break;
            default:
                break;
        }
    }
}