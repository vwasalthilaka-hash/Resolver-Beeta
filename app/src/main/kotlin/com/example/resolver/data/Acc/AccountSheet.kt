package com.example.resolver.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.player.UserProfileManager
import com.example.resolver.ui.theme.AccentWarm
import com.example.resolver.ui.theme.BgMid
import com.example.resolver.ui.theme.TextPrimary
import com.example.resolver.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    onSignedIn: (email: String, name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manager = remember(context) { UserProfileManager(context.applicationContext) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var email by remember { mutableStateOf(manager.activeEmail() ?: "") }
    var name by remember { mutableStateOf("") }
    var savedAccounts by remember { mutableStateOf(manager.allAccounts()) }
    var status by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgMid,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Account & Taste Sync", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Email එකෙන් log වුණාම ඒ user ගේ history, likes සහ suggestions වෙනම save වෙනවා.",
                fontSize = 13.sp,
                color = TextSecondary,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name (Optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                singleLine = true,
                label = { Text("Email address") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (email.contains("@")) {
                            val profile = manager.signIn(email, name)
                            savedAccounts = manager.allAccounts()
                            status = "Signed in as ${profile.displayName}"
                            onSignedIn(profile.email, profile.displayName)
                        } else {
                            status = "Valid email එකක් දාන්න"
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Continue")
                }
                OutlinedButton(
                    onClick = {
                        manager.signOut()
                        status = "Guest mode active"
                    },
                ) {
                    Text("Sign out")
                }
            }

            status?.let {
                Text(it, fontSize = 12.sp, color = AccentWarm)
            }

            if (savedAccounts.isNotEmpty()) {
                Text("Saved profiles on this device", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                savedAccounts.forEach { (accEmail, accName) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val profile = manager.signIn(accEmail, accName)
                                onSignedIn(profile.email, profile.displayName)
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(accName, fontWeight = FontWeight.SemiBold)
                            Text(accEmail, fontSize = 12.sp, color = TextSecondary)
                        }
                        Text("Switch", fontSize = 12.sp, color = AccentWarm)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
