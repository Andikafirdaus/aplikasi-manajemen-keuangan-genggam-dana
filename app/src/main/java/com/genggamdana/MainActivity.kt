package com.genggamdana

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.theme.GenggamDanaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            GenggamDanaTheme {
                GenggamDanaApp(
                    onGoogleSignIn = {
                        // Firebase/Google sign-in is not configured yet, so the
                        // callback only informs the user that authentication is
                        // unavailable. No login success is simulated.
                        Toast.makeText(
                            context,
                            R.string.login_auth_unavailable,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun GenggamDanaPreview() {
    GenggamDanaTheme(darkTheme = false) {
        GenggamDanaApp()
    }
}
