package it.profilsider.giacenze;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Contenitore delle pagine del magazzino tubolari (Powered by Leonardo Piro).
 * Versione "consulta": solo giacenze. Versione "completa": scansione QR, movimenti, etichette.
 * La pagina viene ricaricata dalla rete a ogni apertura, così l'app è sempre aggiornata.
 */
public class MainActivity extends Activity {
    private static final String BASE = "https://leodock.github.io/magazzino/";
    private static final int RICHIESTA_CAMERA = 1;
    private WebView web;
    private boolean primaApertura = true;
    private PermissionRequest richiestaInAttesa;

    @Override
    protected void onCreate(Bundle stato) {
        super.onCreate(stato);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);           // ricorda codice di attivazione, operatore, coda offline
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(online() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);
        web.addJavascriptInterface(new Ponte(), "AppAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(BASE)) return false;
                startActivity(new Intent(Intent.ACTION_VIEW, u));   // altri link nel browser
                return true;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                // la stampa delle etichette passa dal servizio di stampa di Android (o salva PDF)
                v.evaluateJavascript("window.print=function(){AppAndroid.stampa(document.title||'Etichette')}", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                runOnUiThread(() -> {
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(r.getResources());
                    } else {
                        richiestaInAttesa = r;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, RICHIESTA_CAMERA);
                    }
                });
            }
        });
        web.loadUrl(BuildConfig.PAGINA);
    }

    @Override
    public void onRequestPermissionsResult(int codice, String[] permessi, int[] esiti) {
        if (codice != RICHIESTA_CAMERA || richiestaInAttesa == null) return;
        if (esiti.length > 0 && esiti[0] == PackageManager.PERMISSION_GRANTED) richiestaInAttesa.grant(richiestaInAttesa.getResources());
        else richiestaInAttesa.deny();
        richiestaInAttesa = null;
    }

    private class Ponte {
        @JavascriptInterface
        public void stampa(String titolo) {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (pm == null) return;
                pm.print(titolo, web.createPrintDocumentAdapter(titolo),
                        new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (primaApertura) { primaApertura = false; return; }
        // tornando sull'app: scarica di nuovo i dati
        web.getSettings().setCacheMode(online() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);
        web.evaluateJavascript("window.aggiornaDaApp && window.aggiornaDaApp()", null);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private boolean online() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
