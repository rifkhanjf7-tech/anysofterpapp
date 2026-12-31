@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
private fun AuthShell(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BlueDark, Blue)))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        // Anysoft blue logo WITHOUT outer round ring, on a white card.
        Image(
            painter = painterResource(R.drawable.anysoft_blue_logo),
            contentDescription = "Anysoft logo",
            modifier = Modifier.width(220.dp).height(110.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White, RoundedCornerShape(18.dp))
                .padding(10.dp)
                .align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            Prefs.user()?.s("store_name")?.takeIf { it.isNotBlank() } ?: "Anysoft ERP",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Prefs.user()?.s("site_tagline")?.takeIf { it.isNotBlank() }?.let { slogan ->
            Text(
                slogan,
                color = Color(0xFFF5B43C),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
        Text(
            subtitle,
            color = Color(0xFFCFE2FC),
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(24.dp))
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Ink)
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Anysoft Technologies",
            color = Color(0xFFCFE2FC),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Blue,
    unfocusedBorderColor = GreyLight
)

@Composable
fun ServerScreen(onSaved: () -> Unit, onBack: (() -> Unit)? = null) {
    var server by remember { mutableStateOf(Prefs.server) }
    var error by remember { mutableStateOf<String?>(null) }
    AuthShell("Server setup", "Connect to your Anysoft ERP server") {
        OutlinedTextField(
            value = server,
            onValueChange = { server = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Server address") },
            placeholder = { Text(DEFAULT_SERVER) },
            leadingIcon = { Icon(Icons.Filled.Dns, contentDescription = null, tint = Grey) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            colors = fieldColors()
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Example: https://erp.anysoft.lk/demo/",
            color = Grey, fontSize = 12.sp
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = Red, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                val normalized = normalizeServer(server)
                if (!normalized.contains(".")) {
                    error = "Enter a valid server address."
                } else {
                    Prefs.server = normalized
                    onSaved()
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue)
        ) {
            Text("Save & Continue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Back", color = Blue)
            }
        }
    }
}

@Composable
fun LoginScreen(onLoggedIn: () -> Unit, onChangeServer: () -> Unit = {}) {
    // Store Name maps to https://erp.anysoft.lk/<storename>/ — no Change Server.
    var storeName by remember {
        mutableStateOf(
            Prefs.server.trimEnd('/').substringAfter("erp.anysoft.lk/", "")
                .substringBefore('/').ifBlank { "demo" }
        )
    }
    var username by remember { mutableStateOf(Prefs.savedUsername ?: "") }
    var rememberLogin by remember { mutableStateOf(Prefs.rememberLogin) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun doLogin() {
        val store = storeName.trim().lowercase()
        if (!store.matches(Regex("[a-z0-9][a-z0-9_-]*"))) {
            error = "Enter your store name (example: vinta)."
            return
        }
        Prefs.server = "https://erp.anysoft.lk/$store/"
        if (username.isBlank() || password.isBlank()) {
            error = "Enter your username and password."
            return
        }
        loading = true
        error = null
        scope.launch {
            try {
                Api.login(username.trim(), password, rememberLogin)
                onLoggedIn()
            } catch (e: ApiException) {
                error = e.message
            } catch (e: Exception) {
                error = "Login failed. Please try again."
            } finally {
                loading = false
            }
        }
    }

    AuthShell("Welcome back", "Sign in to your ERP account") {
        OutlinedTextField(
            value = storeName,
            onValueChange = { storeName = it.trim() },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Store Name") },
            placeholder = { Text("vinta") },
            leadingIcon = { Icon(Icons.Filled.Dns, contentDescription = null, tint = Grey) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            colors = fieldColors()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "erp.anysoft.lk/${storeName.trim().lowercase().ifBlank { "storename" }}/",
            color = Grey, fontSize = 12.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = Grey) },
            singleLine = true,
            colors = fieldColors()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = Grey) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = Grey
                    )
                }
            },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = fieldColors()
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
                .clickable { rememberLogin = !rememberLogin }
        ) {
            Checkbox(
                checked = rememberLogin,
                onCheckedChange = { rememberLogin = it }
            )
            Column {
                Text("Remember login", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    "Stay signed in on this phone until you log out",
                    color = Grey, fontSize = 12.sp
                )
            }
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(RedLight, RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Text(error!!, color = Red, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { doLogin() },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue)
        ) {
            if (loading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Signing in...", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            } else {
                Text("Login", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}
