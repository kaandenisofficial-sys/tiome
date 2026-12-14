package tiome.denismedia.com.ui

import android.app.DatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.Period
import java.util.Locale
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel

/** Layout, field order, spacing and locked main photo from SettingsView 1.8.93. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NativeProfileEditorOverlay(state: NativeAppState, viewModel: NativeAppViewModel) {
    val profile = state.profile ?: return
    val context = LocalContext.current
    var name by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.name) }
    var username by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.username) }
    var age by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.age.toString()) }
    var birthDate by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.birthDate) }
    var bio by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.bio) }
    var relationshipGoal by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.relationshipGoal) }
    var occupation by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.occupation) }
    var education by rememberSaveable(profile.id, profile.updatedAt) { mutableStateOf(profile.education) }
    var interests by remember(profile.id, profile.updatedAt) { mutableStateOf(profile.interests.distinct().take(5)) }
    var category by rememberSaveable(profile.id) { mutableStateOf(interestGroups.first().id) }
    var photos by remember(profile.id, profile.updatedAt) { mutableStateOf(profile.images.take(4)) }
    var pending by remember(profile.id) { mutableStateOf(listOf<Uri>()) }
    var localError by rememberSaveable(profile.id) { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && photos.size + pending.size < 4 && uri !in pending) pending = pending + uri
    }
    val actualAge = runCatching { Period.between(LocalDate.parse(birthDate), LocalDate.now()).years }.getOrNull() ?: age.toIntOrNull()
    val headerLine = MaterialTheme.colorScheme.outlineVariant
    val canSave = !state.isSending && name.trim().isNotBlank() && username.length in 2..10 && actualAge != null && actualAge >= 18 && photos.size + pending.size in 1..4
    fun toggleInterest(option: String) {
        when {
            option in interests -> interests = interests - option
            interests.size < 5 -> interests = interests + option
            else -> localError = "En fazla 5 hobi seçebilirsin."
        }
    }
    fun save() {
        if (!canSave) return
        val groups = interests.groupBy { interest ->
            interestGroups.firstOrNull { interest in it.options }?.label ?: "Diger"
        }
        viewModel.saveProfileWithPhotos(profile.copy(
            name = name.trim(), username = username.lowercase(Locale.ROOT), age = actualAge!!,
            birthDate = birthDate, bio = bio, occupation = occupation.trim(), education = education.trim(),
            relationshipGoal = relationshipGoal, interests = interests, interestCategories = groups,
            images = photos, updatedAt = System.currentTimeMillis(),
        ), pending)
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().height(64.dp).background(MaterialTheme.colorScheme.background).drawBehind { drawLine(headerLine, Offset(0f, size.height - .5.dp.toPx()), Offset(size.width, size.height - .5.dp.toPx()), 1.dp.toPx()) }.padding(bottom = 1.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp)) {
                    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(enabled = !state.isSending, onClick = viewModel::closeOverlay), contentAlignment = Alignment.Center) {
                        TiomeLucide("x", Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant, description = tr("Geri"))
                    }
                }
                Text(tr("Profili Düzenle"), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium.copy(lineHeight = 26.4.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Row(Modifier.width(72.dp).alpha(if (canSave) 1f else .5f).clickable(enabled = canSave) { save() }, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (state.isSending) FlameLoader(16.dp) else TiomeLucide("check", Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text(tr("Kaydet"), style = MaterialTheme.typography.bodyLarge)
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 114.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                item {
                    Column {
                        EditorLabel("Kullanıcı Adı", "${username.length}/10")
                        EditorInput(username, { username = normalizeOnboardingUsername(it) }, nameField = true, prefix = "@ ")
                        Text("@${username.ifBlank { "kullanici" }} ${tr("benzersiz olmalı.")}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 16.sp), color = Color(0xFFA1A1AA))
                    }
                }
                item { Column { EditorLabel("Profilde Görünen Ad", "${name.trim().length}/32"); EditorInput(name, { name = it.take(32) }, nameField = true) } }
                item { Column { EditorLabel("Yaş"); EditorInput(age, { age = it.filter(Char::isDigit).take(3) }, keyboardType = KeyboardType.Number) } }
                item {
                    Column {
                        EditorLabel("Doğum Tarihi")
                        Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)).clickable {
                            val current = runCatching { LocalDate.parse(birthDate) }.getOrNull() ?: LocalDate.now().minusYears((age.toIntOrNull() ?: 25).toLong())
                            DatePickerDialog(context, { _, year, month, day ->
                                birthDate = LocalDate.of(year, month + 1, day).toString()
                                age = Period.between(LocalDate.parse(birthDate), LocalDate.now()).years.toString()
                            }, current.year, current.monthValue - 1, current.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                        }.padding(horizontal = 17.dp), contentAlignment = Alignment.CenterStart) {
                            Text(if (birthDate.isBlank()) tr("gg.aa.yyyy") else runCatching { LocalDate.parse(birthDate).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")) }.getOrDefault(birthDate), style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
                            TiomeLucide("calendar-days", Modifier.align(Alignment.CenterEnd).size(16.dp))
                        }
                        if (birthDate.isNotBlank()) Text("${tr("Kaydedilecek yaş:")} ${actualAge ?: age}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFA1A1AA))
                    }
                }
                item { Column { EditorLabel("Hakkında"); EditorInput(bio, { bio = it.take(500) }, multiline = true); Spacer(Modifier.height(6.dp)) } }
                item { Column { EditorLabel("Tanışma Amacı"); EditorChoice(relationshipGoal, listOf("", "Ciddi ilişki", "Yeni arkadaşlık", "Sohbet ve tanışma", "Akışına bırak")) { relationshipGoal = it } } }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column { EditorLabel("Meslek"); EditorInput(occupation, { occupation = it.take(60) }) }
                        Column { EditorLabel("Eğitim"); EditorInput(education, { education = it.take(80) }) }
                    }
                }
                item {
                    Column {
                        EditorLabel("Hobiler", "${interests.size}/5")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(interestGroups, key = { it.id }) { group ->
                                val selected = category == group.id
                                Box(Modifier.background(if (selected) Color.Black else MaterialTheme.colorScheme.surfaceVariant, CircleShape).clickable { category = group.id }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(tr(group.label), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, lineHeight = 16.sp), color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(shape = RoundedCornerShape(16.dp), color = Color(if (tiomeIsDark()) 0xFF09090B else 0xFFFAFAFA), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            FlowRow(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                interestGroups.first { it.id == category }.options.forEach { option ->
                                    val selected = option in interests
                                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f) else MaterialTheme.colorScheme.surface).border(1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).clickable { toggleInterest(option) }.padding(horizontal = 13.dp, vertical = 9.dp)) {
                                        Text(tr(option), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 16.sp), color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            interests.forEach { option ->
                                Row(Modifier.background(MaterialTheme.colorScheme.onSurface, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tr(option), style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp), color = MaterialTheme.colorScheme.surface)
                                    Spacer(Modifier.width(6.dp)); TiomeLucide("x", Modifier.size(12.dp).clickable { toggleInterest(option) }, MaterialTheme.colorScheme.surface)
                                }
                            }
                        }
                    }
                }
                item {
                    Column {
                        EditorLabel("Fotoğraflar (Max 4 Adet)", "${photos.size + pending.size} / 4 ${tr("Fotoğraf")}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (photos.map { it to false } + pending.map { it.toString() to true }).forEachIndexed { index, (url, isPending) ->
                                Box(Modifier.weight(1f).aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))) {
                                    ProfileImage(url, tr("Fotoğraf"), Modifier.fillMaxSize())
                                    if (index == 0 && !isPending) {
                                        Box(Modifier.align(Alignment.BottomCenter).padding(4.dp).fillMaxWidth().background(Color.Black.copy(alpha = .85f), RoundedCornerShape(6.dp)).padding(horizontal = 1.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                                            Text(tr("Kilitli"), style = MaterialTheme.typography.bodySmall.copy(fontSize = 7.sp, lineHeight = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .35.sp), color = Color.White, maxLines = 1)
                                        }
                                    } else {
                                        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).background(Color.Black.copy(alpha = .6f), CircleShape).clickable {
                                            if (isPending) pending = pending.filter { it.toString() != url } else photos = photos.filterIndexed { i, _ -> i != index }
                                        }, contentAlignment = Alignment.Center) { TiomeLucide("x", Modifier.size(14.dp), Color.White, description = tr("Fotoğrafı Kaldır")) }
                                    }
                                }
                            }
                            if (photos.size + pending.size < 4) Box(Modifier.weight(1f).aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).clickable(enabled = !state.isSending) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("+", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFA1A1AA))
                                    Text(tr("Yükle"), style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp, lineHeight = 12.sp), color = Color(0xFFA1A1AA))
                                }
                            }
                            repeat((4 - photos.size - pending.size - if (photos.size + pending.size < 4) 1 else 0).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
    if (localError.isNotBlank()) AlertDialog(onDismissRequest = { localError = "" }, title = { Text(tr("Hobiler")) }, text = { Text(tr(localError)) }, confirmButton = { TextButton({ localError = "" }) { Text(tr("Tamam")) } })
}

@Composable
private fun EditorLabel(title: String, counter: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(tr(title), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, lineHeight = 20.sp), color = Color(if (tiomeIsDark()) 0xFFD4D4D8 else 0xFF3F3F46))
        if (counter != null) Text(counter, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), color = Color(0xFFA1A1AA))
    }
}

@Composable
private fun EditorInput(value: String, onChange: (String) -> Unit, nameField: Boolean = false, prefix: String = "", multiline: Boolean = false, keyboardType: KeyboardType = KeyboardType.Text) {
    val style = (if (nameField) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge).copy(fontSize = 16.sp, lineHeight = 24.sp)
    BasicTextField(value, onChange, Modifier.fillMaxWidth().height(if (multiline) 122.dp else 50.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)).padding(horizontal = 17.dp, vertical = 13.dp),
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface), singleLine = !multiline,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = !nameField), decorationBox = { inner -> Row { if (prefix.isNotBlank()) Text(prefix, style = style); Box(Modifier.weight(1f)) { inner() } } })
}

@Composable
private fun EditorChoice(value: String, options: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)).clickable { expanded = true }.padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(value.ifBlank { "Seç" }), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
            TiomeLucide("chevron-down", Modifier.size(16.dp))
        }
        DropdownMenu(expanded, { expanded = false }) { options.forEach { option -> DropdownMenuItem({ Text(tr(option.ifBlank { "Seç" })) }, { onChange(option); expanded = false }) } }
    }
}
