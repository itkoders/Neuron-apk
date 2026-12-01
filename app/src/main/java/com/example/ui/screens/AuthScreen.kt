package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.remote.GoogleAuthHelper
import com.example.data.remote.TelegramTeacherAuthHelper
import com.example.ui.components.CleanCard
import com.example.ui.components.WinterFrostBackdrop
import com.example.ui.components.softNeumorphic
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FrostCyanGlow
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.SuccessGreen
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AuthEntryMode(
    val titleUz: String,
    val subtitleUz: String,
    val imageRes: Int
) {
    TEACHER_ADMIN(
        titleUz = "Ustoz / Markaz",
        subtitleUz = "Dars, test va to‘lovlar",
        imageRes = R.drawable.img_auth_teacher
    ),
    PARENT_PORTAL(
        titleUz = "Ota-ona kabineti",
        subtitleUz = "Natija va davomat",
        imageRes = R.drawable.img_auth_parent
    )
}

@Composable
fun AuthScreen(
    onBeforeTeacherSignIn: suspend () -> Unit = {},
    onAuthSuccess: () -> Unit,
    onParentAuthFlowStateChanged: (Boolean) -> Unit = {},
    onVerifyParentPortal: suspend (login: String, code: String) -> Result<Unit> = { _, _ -> Result.success(Unit) }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var entryMode by remember { mutableStateOf(AuthEntryMode.TEACHER_ADMIN) }
    var parentLogin by remember { mutableStateOf("") }
    var parentCode by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(entryMode) {
        // Keep automatic Google sign-in within the existing parent entry flow.
        // New teacher accounts start with Telegram authentication instead.
        if (entryMode == AuthEntryMode.PARENT_PORTAL) {
            delay(120L)
            GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    WinterFrostBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Illustrated Soft-UI Frost Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .softNeumorphic(cornerRadius = 28.dp, accentGlow = FrostCyanGlow)
                    .clip(RoundedCornerShape(28.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_auth_hero),
                    contentDescription = "Ta'lim Nazorati markaziy tasviri",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    PrimaryBlueDark.copy(alpha = 0.14f),
                                    PrimaryBlue.copy(alpha = 0.56f),
                                    PrimaryBlueDark.copy(alpha = 0.92f)
                                )
                            )
                        )
                        .padding(20.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Column {
                        Surface(
                            color = Color.White.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    Icons.Default.School,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "O‘quv markazlari va repetitorlar uchun",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "TA'LIM NAZORATI",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Testlar, davomat, uy vazifalari va oylik to‘lovlarni oson nazorat qiling.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.94f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 2. Illustrated Interactive Role Switcher Cards
            Text(
                text = "Kim sifatida kirmoqchisiz?",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AuthEntryMode.entries.forEach { mode ->
                    AuthRoleSelectorCard(
                        mode = mode,
                        selected = entryMode == mode,
                        onClick = {
                            if (!isLoading) {
                                entryMode = mode
                                errorMessage = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_mode_${mode.name}")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3. Smooth Animated Auth Card
            CleanCard(
                modifier = Modifier.fillMaxWidth(),
                accentGlow = if (entryMode == AuthEntryMode.TEACHER_ADMIN) PrimaryBlue else FrostCyanGlow
            ) {
                AnimatedContent(
                    targetState = entryMode,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(240)) {
                            if (targetState == AuthEntryMode.PARENT_PORTAL) it / 8 else -it / 8
                        }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) {
                            if (targetState == AuthEntryMode.PARENT_PORTAL) -it / 10 else it / 10
                        })
                    },
                    label = "auth_mode_card_transition"
                ) { mode ->
                    if (mode == AuthEntryMode.TEACHER_ADMIN) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Illustrated Header Strip
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_auth_teacher),
                                    contentDescription = "Ustoz ishchi maydoni",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ustoz va markaz kirishi",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Yangi ustoz akkauntini Telegram orqali oching. Avvalgi akkauntlar uchun Google kirish ham saqlangan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(16.dp))

                            FeatureHighlightRow(
                                icon = Icons.Default.CameraAlt,
                                title = "Qog‘oz va onlayn testlar",
                                subtitle = "Word/Excel’dan test yuklash, PDF varaqalar va kamera orqali avtomatik tekshirish."
                            )
                            Spacer(Modifier.height(10.dp))
                            FeatureHighlightRow(
                                icon = Icons.Default.Analytics,
                                title = "Adolatli Rasch tahlili",
                                subtitle = "O‘quvchining haqiqiy bilim darajasi (Theta) va qaysi mavzuda qiynalayotganini ko‘rsatadi."
                            )
                            Spacer(Modifier.height(10.dp))
                            FeatureHighlightRow(
                                icon = Icons.Default.NotificationsActive,
                                title = "Aqlli bildirishnomalar va kabinet",
                                subtitle = "To‘lov, uy vazifasi va davomat xabarlari telefon va ota-ona kabinetiga boradi."
                            )

                            if (errorMessage != null) {
                                Spacer(Modifier.height(14.dp))
                                ErrorBanner(errorMessage!!)
                            }

                            Spacer(Modifier.height(18.dp))

                            Button(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    scope.launch {
                                        onBeforeTeacherSignIn()
                                        val result = TelegramTeacherAuthHelper.signIn(context)
                                        result.onSuccess {
                                            isLoading = false
                                            onAuthSuccess()
                                        }.onFailure { error ->
                                            isLoading = false
                                            errorMessage = error.localizedMessage
                                                ?: "Telegram orqali kirishda xatolik yuz berdi."
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("telegram_teacher_sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Telegram orqali yangi akkaunt yaratish",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Telegram sahifasida hisobingizni tasdiqlang. Tasdiqlangach ilovaga qayting.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))

                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    scope.launch {
                                        onBeforeTeacherSignIn()
                                        GoogleAuthHelper.onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isLoading = false
                                                onAuthSuccess()
                                            },
                                            onAuthError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isLoading = false
                                            }
                                        )
                                    }
                                },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("legacy_google_sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.2.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Eski akkaunt — Google bilan kirish",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Illustrated Parent Portal Banner
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_auth_parent),
                                    contentDescription = "Ota-ona va o'quvchi kabineti",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    PrimaryBlueDark.copy(alpha = 0.86f),
                                                    PrimaryBlue.copy(alpha = 0.35f)
                                                )
                                            )
                                        )
                                        .padding(14.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth(0.72f)) {
                                        Text(
                                            text = "Ota-ona va o‘quvchi kabineti",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Farzandingizning baholari, davomati va to‘lovlarini uydan kuzating.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.92f)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            // Clear 3-step guide box
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Kirish tartibi: Ustozingiz bergan login (masalan: azizbek.rahimov.482) va kirish kodini (masalan: AR-7394) yozing. So‘ng xavfsizlik uchun Google hisobingizni tasdiqlang.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            OutlinedTextField(
                                value = parentLogin,
                                onValueChange = { parentLogin = it },
                                label = { Text("Shaxsiy login") },
                                placeholder = { Text("Masalan: azizbek.rahimov.482") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parent_login_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = parentCode,
                                onValueChange = { parentCode = it },
                                label = { Text("Maxsus kirish kodi") },
                                placeholder = { Text("Masalan: AR-7394") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parent_code_input")
                            )

                            if (errorMessage != null) {
                                Spacer(Modifier.height(14.dp))
                                ErrorBanner(errorMessage!!)
                            }

                            Spacer(Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    if (parentLogin.isBlank() || parentCode.isBlank()) {
                                        errorMessage = "Iltimos, login va kirish kodini to‘liq kiriting."
                                        return@Button
                                    }
                                    errorMessage = null
                                    isLoading = true
                                    onParentAuthFlowStateChanged(true)

                                    val proceedVerification: () -> Unit = {
                                        scope.launch {
                                            val res = onVerifyParentPortal(parentLogin, parentCode)
                                            res.onSuccess {
                                                isLoading = false
                                                onParentAuthFlowStateChanged(false)
                                            }.onFailure { err ->
                                                // Sign out if a parent entered an invalid code so they aren't routed to teacher workspace
                                                GoogleAuthHelper.signOut(
                                                    credentialManager = credentialManager,
                                                    scope = scope,
                                                    onSignOutComplete = {
                                                        isLoading = false
                                                        onParentAuthFlowStateChanged(false)
                                                        errorMessage = err.localizedMessage
                                                            ?: "Login yoki kirish kodi noto‘g‘ri."
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    if (Firebase.auth.currentUser != null) {
                                        proceedVerification()
                                    } else {
                                        GoogleAuthHelper.onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = { proceedVerification() },
                                            onAuthError = { msg ->
                                                isLoading = false
                                                onParentAuthFlowStateChanged(false)
                                                errorMessage = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isLoading = false
                                                onParentAuthFlowStateChanged(false)
                                            }
                                        )
                                    }
                                },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("parent_portal_sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Kabinetni ochish",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthRoleSelectorCard(
    mode: AuthEntryMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "role_card_scale"
    )

    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val accent = if (selected) MaterialTheme.colorScheme.primary else null

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .softNeumorphic(cornerRadius = 20.dp, pressed = pressed, accentGlow = accent)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = onClick
            )
    ) {
        Surface(
            color = Color.Transparent,
            border = BorderStroke(if (selected) 1.8.dp else 0.dp, borderColor),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(10.dp)
            ) {
                Image(
                    painter = painterResource(id = mode.imageRes),
                    contentDescription = mode.titleUz,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = mode.titleUz,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Tanlangan",
                                tint = SuccessGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = mode.subtitleUz,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = ErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = ErrorRed,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
