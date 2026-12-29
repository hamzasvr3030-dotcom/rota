package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================ Notlar ============================
@Composable
fun NotesScreen() {
    var tag by remember { mutableStateOf<String?>(null) }
    var archived by remember { mutableStateOf(false) }
    val notes = Store.data.notes.filter { it.archived == archived && (tag == null || tag in it.tags) }
        .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Notlar", back = { Nav.back() }) {
            IconButton(onClick = { Nav.go(Route.Secim("not")) }) { Icon(Icons.Rounded.Checklist, "Çoklu seç") }
            IconButton(onClick = { archived = !archived }) { Icon(if (archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, if (archived) "Notlar" else "Arşiv") }
            IconButton(onClick = { Nav.go(Route.NoteEdit()) }) { Icon(Icons.Rounded.Add, "Not ekle") }
        }
        val tags = Store.data.notes.flatMap { it.tags }.distinct()
        if (tags.isNotEmpty()) PillRow(listOf<String?>(null) + tags, tag, { it?.let { t -> "#$t" } ?: "Tümü" }, RC.Pink) { tag = it }
        if (archived) Text("Arşivlenmiş notlar", color = Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        if (notes.isEmpty()) Empty(Icons.AutoMirrored.Rounded.Notes, if (archived) "Arşiv boş" else "Not yok", "Serbest notlar al; görev, kitap, yapım ya da güne bağla.", if (archived) null else "Not ekle") { Nav.go(Route.NoteEdit()) }
        LazyColumn(contentPadding = PaddingValues(16.dp)) { items(notes, key = { it.id }) { NoteCard(it) } }
    }
}

@Composable
fun NoteCard(n: Note) {
    RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { Nav.go(Route.NoteEdit(n.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (n.pinned) Icon(Icons.Rounded.PushPin, "Sabit", tint = RC.Blue, modifier = Modifier.size(16.dp).padding(end = 4.dp))
            Text(n.title.ifBlank { "Başlıksız not" }, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (n.fav) Icon(Icons.Rounded.Star, "Favori", tint = RC.Yellow, modifier = Modifier.size(18.dp))
        }
        if (n.body.isNotBlank()) Text(RichText.render(n.body.take(240)), color = Muted, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        val meta = (n.tags.map { "#$it" } + n.links.map { "${it.kind.label}: ${Store.title(it)}" }).joinToString(" · ")
        Text((if (meta.isNotBlank()) "$meta · " else "") + Fmt.stamp(n.updated), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Basit biçim: **kalın**, *italik*, - madde, [ ] onay kutusu */
object RichText {
    private val bold = Regex("""\*\*(.+?)\*\*"""); private val ital = Regex("""(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)""")
    fun render(s: String): AnnotatedString = buildAnnotatedString {
        s.lines().forEachIndexed { li, raw ->
            if (li > 0) append("\n")
            val line = when {
                raw.startsWith("- ") -> "•  " + raw.drop(2)
                raw.startsWith("[ ] ") -> "☐  " + raw.drop(4)
                raw.startsWith("[x] ", true) -> "☑  " + raw.drop(4)
                else -> raw
            }
            var i = 0
            val tokens = (bold.findAll(line).map { it to true } + ital.findAll(line).map { it to false }).sortedBy { it.first.range.first }
            var lastEnd = 0
            for ((m, isBold) in tokens) {
                if (m.range.first < lastEnd) continue
                append(line.substring(lastEnd, m.range.first))
                withStyle(if (isBold) SpanStyle(fontWeight = FontWeight.Bold) else SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[1]) }
                lastEnd = m.range.last + 1; i++
            }
            append(line.substring(lastEnd))
        }
    }
}

@Composable
fun NoteEditScreen(id: String?, link: LinkRef?) {
    val ex = id?.let { i -> Store.data.notes.firstOrNull { it.id == i } }
    var n by remember { mutableStateOf(ex ?: Note(title = "", links = listOfNotNull(link))) }
    var preview by remember { mutableStateOf(false) }
    var linkPick by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    var tplMenu by remember { mutableStateOf(false) }
    fun save() { if (n.title.isNotBlank() || n.body.isNotBlank()) Store.saveNote(n) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (ex == null) "Yeni not" else "Not", back = { save(); Nav.back() }) {
            IconButton(onClick = { n = n.copy(pinned = !n.pinned) }) { Icon(Icons.Rounded.PushPin, "Sabitle", tint = if (n.pinned) RC.Blue else Muted) }
            IconButton(onClick = { n = n.copy(fav = !n.fav) }) { Icon(if (n.fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Favori", tint = if (n.fav) RC.Yellow else Muted) }
            IconButton(onClick = { preview = !preview }) { Icon(if (preview) Icons.Rounded.Edit else Icons.Rounded.Visibility, if (preview) "Düzenle" else "Önizle") }
            if (ex != null) IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Field(n.title, { n = n.copy(title = it) }, "Başlık")
            Spacer(Modifier.height(8.dp))
            if (preview) RCard(Modifier.fillMaxWidth()) { Text(RichText.render(n.body.ifBlank { "(boş)" })) }
            else {
                Field(n.body, { n = n.copy(body = it) }, "Not", singleLine = false, minLines = 8)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Chipish("**Kalın**") { n = n.copy(body = n.body + "**metin**") }
                    Chipish("*İtalik*") { n = n.copy(body = n.body + "*metin*") }
                    Chipish("• Madde") { n = n.copy(body = n.body + (if (n.body.isEmpty() || n.body.endsWith("\n")) "" else "\n") + "- ") }
                    Chipish("☐ Kutu") { n = n.copy(body = n.body + (if (n.body.isEmpty() || n.body.endsWith("\n")) "" else "\n") + "[ ] ") }
                    Box {
                        Chipish("Şablon") { tplMenu = true }
                        DropdownMenu(tplMenu, { tplMenu = false }) {
                            DropdownMenuItem({ Text("Alıntı") }, { n = n.copy(body = n.body + "> \"\"\n— Kaynak, s. \n\nNeden önemli:\n"); tplMenu = false })
                            DropdownMenuItem({ Text("İnceleme") }, { n = n.copy(body = n.body + "**Puan:** /5\n**Sevdiklerim:**\n- \n**Sevmediklerim:**\n- \n**Tek cümleyle:** "); tplMenu = false })
                            DropdownMenuItem({ Text("Toplantı/ders notu") }, { n = n.copy(body = n.body + "**Konu:** \n**Önemli noktalar:**\n- \n**Yapılacaklar:**\n[ ] "); tplMenu = false })
                        }
                    }
                }
            }
            TagEditor(n.tags) { n = n.copy(tags = it) }
            SmallLabel("Bağlantılar")
            n.links.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${l.kind.label}: ${Store.title(l)}", Modifier.weight(1f).clickable { save(); Nav.open(l) }, color = RC.Blue)
                    IconButton(onClick = { n = n.copy(links = n.links - l) }) { Icon(Icons.Rounded.Close, "Kaldır", tint = Muted) }
                }
            }
            TextButton(onClick = { linkPick = true }) { Icon(Icons.Rounded.Link, null); Text("  Kayda bağla") }
            if (ex != null) TextButton(onClick = { Store.saveNote(n.copy(archived = !n.archived)); Nav.back() }) { Text(if (n.archived) "Arşivden çıkar" else "Arşivle") }
            Spacer(Modifier.height(60.dp))
        }
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, color = RC.Pink, enabled = n.title.isNotBlank() || n.body.isNotBlank()) { save(); Nav.back() }
    }
    if (linkPick) LinkPicker({ linkPick = false }) { r -> if (r !in n.links) n = n.copy(links = n.links + r) }
    if (del) Confirm("Notu sil", "Not çöp kutusuna taşınacak.", onDismiss = { del = false }) { Store.deleteNote(n.id); Nav.back() }
}

/** Herhangi bir kaydı seçmek için arama penceresi. */
@Composable
fun LinkPicker(dismiss: () -> Unit, onPick: (LinkRef) -> Unit) {
    var q by remember { mutableStateOf("") }
    var dayPick by remember { mutableStateOf(false) }
    val hits = remember(q) { if (q.isBlank()) recent() else Search.run(q).filter { it.noteId == null } }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Kayda bağla") },
        text = {
            Column {
                Field(q, { q = it }, "Ara: görev, kitap, yapım, hedef…")
                TextButton(onClick = { dayPick = true }) { Icon(Icons.Rounded.CalendarMonth, null); Text("  Takvim gününe bağla") }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(hits) { h ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(LinkRef(h.kind, h.id)); dismiss() }.padding(vertical = 8.dp)) {
                            Text(h.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.kind.label + " · " + h.context, color = Muted, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Kapat") } })
    if (dayPick) DatePick(today(), { dayPick = false }) { d -> d?.let { onPick(LinkRef(LinkKind.DAY, it.toString())); dismiss() } }
}

private fun recent(): List<Hit> {
    val d = Store.data
    return d.tasks.sortedByDescending { it.updated }.take(5).map { Hit(LinkKind.TASK, it.id, it.title, it.status.label) } +
        d.books.sortedByDescending { it.updated }.take(4).map { Hit(LinkKind.BOOK, it.id, it.title, it.author) } +
        d.media.sortedByDescending { it.updated }.take(4).map { Hit(LinkKind.MEDIA, it.id, it.title, it.type.label) } +
        d.goals.take(3).map { Hit(LinkKind.GOAL, it.id, it.title, "Hedef") }
}

// ============================ Evrensel arama ============================
@Composable
fun SearchScreen(tagIn: String?) {
    var q by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<LinkKind?>(null) }
    var tag by remember { mutableStateOf(tagIn) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tagIn == null) runCatching { fr.requestFocus() } }
    val hits = remember(q, kind, tag, Store.data) { Search.run(q, kinds = kind?.let { setOf(it) } ?: LinkKind.entries.toSet(), tag = tag) }
    fun keep(qq: String) { if (qq.isBlank()) return; Store.settings { it.copy(recentSearches = (listOf(qq) + it.recentSearches.filter { s -> s != qq }).take(8)) } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ara", back = { keep(q.trim()); Nav.back() })
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(fr), placeholder = { Text("Görev, kitap, alıntı, film, not…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Temizle") } },
            singleLine = true, shape = RoundedCornerShape(16.dp))
        Spacer(Modifier.height(8.dp))
        PillRow(listOf<LinkKind?>(null, LinkKind.TASK, LinkKind.BOOK, LinkKind.MEDIA, LinkKind.DAY, LinkKind.GOAL, LinkKind.HABIT), kind, { if (it == null) "Hepsi" else if (it == LinkKind.DAY) "Not" else it.label }) { kind = it }
        if (tag != null) Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Badge2("#$tag", RC.Purple); Chipish("Kaldır") { tag = null } }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            if (q.isBlank() && tag == null) {
                val rs = Store.s.recentSearches
                if (rs.isNotEmpty()) { item { Text("Son aramalar", style = Label, color = Muted) }; items(rs) { r -> Row2(Icons.Rounded.History, r, null, Muted) { q = r } } }
                val tags = Store.allTags()
                if (tags.isNotEmpty()) item {
                    Text("Etiketler", style = Label, color = Muted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tags.forEach { t -> Pill("#$t", false, RC.Purple) { tag = t } } }
                }
            } else if (hits.isEmpty()) item { Empty(Icons.Rounded.SearchOff, "Sonuç yok", "Farklı bir kelime dene. Arama Türkçe karakter duyarsızdır (ı=i, ş=s…).") }
            else {
                item { Text("${hits.size} sonuç", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }
                items(hits) { h ->
                    val (ic, c) = kindIcon(h.kind)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        keep(q.trim()); if (h.noteId != null) Nav.go(Route.NoteEdit(h.noteId)) else Nav.open(LinkRef(h.kind, h.id))
                    }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(ic, c, 36.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(h.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (h.noteId != null) "Not" else h.kind.label) + " · " + h.context, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

fun kindIcon(k: LinkKind) = when (k) {
    LinkKind.TASK -> Icons.Rounded.TaskAlt to RC.Orange; LinkKind.BOOK -> Icons.AutoMirrored_MenuBook to RC.BookBlue
    LinkKind.MEDIA -> Icons.Rounded.PlayCircle to RC.Purple; LinkKind.GOAL -> Icons.Rounded.Flag to RC.Yellow
    LinkKind.HABIT -> Icons.Rounded.Repeat to RC.Green; LinkKind.DAY -> Icons.AutoMirrored.Rounded.Notes to RC.Pink
}

// ============================ Etiketler ============================
@Composable
fun TagsScreen() {
    var rename by remember { mutableStateOf<String?>(null) }
    var del by remember { mutableStateOf<String?>(null) }
    val d = Store.data
    val tags = Store.allTags()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Etiketler", back = { Nav.back() })
        if (tags.isEmpty()) Empty(Icons.Rounded.Sell, "Etiket yok", "Görev, kitap, yapım ya da notlara etiket ekleyince burada listelenir.")
        Text("Bir etiketi başka bir etiketin adıyla yeniden adlandırırsan ikisi birleşir.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp))
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(tags) { t ->
                val n = d.tasks.count { t in it.tags } + d.notes.count { t in it.tags } + d.books.count { t in it.tags } + d.media.count { t in it.tags }
                val color = d.tags.firstOrNull { it.name == t }?.color ?: 0
                RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(RC.tag(color)).clickable { Store.setTagColor(t, color + 1) })
                        Text("#$t", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp).weight(1f).clickable { Nav.go(Route.Search(t)) })
                        Text("$n kayıt", color = Muted, fontSize = 13.sp)
                        IconButton(onClick = { rename = t }) { Icon(Icons.Rounded.Edit, "Yeniden adlandır") }
                        IconButton(onClick = { del = t }) { Icon(Icons.Rounded.Delete, "Sil", tint = Muted) }
                    }
                }
            }
        }
    }
    rename?.let { old ->
        var v by remember(old) { mutableStateOf(old) }
        AlertDialog(onDismissRequest = { rename = null }, title = { Text("Etiketi yeniden adlandır") }, text = { Field(v, { v = it.replace(" ", "-").removePrefix("#") }, "Yeni ad") },
            confirmButton = { TextButton(enabled = v.isNotBlank(), onClick = { Store.renameTag(old, v.trim()); rename = null }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Vazgeç") } })
    }
    del?.let { t -> Confirm("Etiketi sil", "#$t tüm kayıtlardan kaldırılacak (kayıtlar silinmez).", onDismiss = { del = null }) { Store.deleteTag(t) } }
}

// ============================ Koleksiyonlar ============================
@Composable
fun CollectionsScreen() {
    var add by remember { mutableStateOf(false) }
    val cols = Store.data.collections
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Koleksiyonlar", back = { Nav.back() }) { IconButton(onClick = { add = true }) { Icon(Icons.Rounded.Add, "Yeni") } }
        if (cols.isEmpty()) Empty(Icons.Rounded.CollectionsBookmark, "Koleksiyon yok", "Tema, proje, kitap seçkisi ya da izleme listesi oluştur.", "Koleksiyon oluştur") { add = true }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(cols, key = { it.id }) { c ->
                RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { Nav.go(Route.CollectionDetail(c.id)) }) {
                    Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text("${c.items.size} kayıt" + if (c.desc.isNotBlank()) " · ${c.desc}" else "", color = Muted, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
    if (add) {
        var name by remember { mutableStateOf("") }; var desc by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { add = false }, title = { Text("Yeni koleksiyon") },
            text = { Column { Field(name, { name = it }, "Ad"); Spacer(Modifier.height(8.dp)); Field(desc, { desc = it }, "Açıklama") } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { val c = Collection(name = name.trim(), desc = desc.trim()); Store.saveCollection(c); add = false; Nav.go(Route.CollectionDetail(c.id)) }) { Text("Oluştur") } },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Vazgeç") } })
    }
}

@Composable
fun CollectionDetailScreen(id: String) {
    val c = Store.data.collections.firstOrNull { it.id == id } ?: return Missing("Koleksiyon")
    var pick by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(c.name, back = { Nav.back() }) {
            IconButton(onClick = { pick = true }) { Icon(Icons.Rounded.Add, "Kayıt ekle") }
            IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        if (c.desc.isNotBlank()) Text(c.desc, color = Muted, modifier = Modifier.padding(horizontal = 20.dp))
        if (c.items.isEmpty()) Empty(Icons.Rounded.CollectionsBookmark, "Boş koleksiyon", "Görev, kitap, yapım ya da hedef ekle.", "Kayıt ekle") { pick = true }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(c.items) { r ->
                val (ic, col) = kindIcon(r.kind)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Nav.open(r) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(ic, col, 36.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) { Text(Store.title(r), fontWeight = FontWeight.Medium); Text(r.kind.label, color = Muted, fontSize = 12.sp) }
                    IconButton(onClick = { Store.saveCollection(c.copy(items = c.items - r)) }) { Icon(Icons.Rounded.Close, "Çıkar", tint = Muted) }
                }
            }
        }
    }
    if (pick) LinkPicker({ pick = false }) { r -> if (r !in c.items) Store.saveCollection(c.copy(items = c.items + r)) }
    if (del) Confirm("Koleksiyonu sil", "Sadece koleksiyon silinir; içindeki kayıtlar kalır.", onDismiss = { del = false }) { Store.deleteCollection(id); Nav.back() }
}

// ============================ Etkinlik akışı ============================
@Composable
fun ActivityScreen() {
    var filter by remember { mutableStateOf<String?>(null) }
    val acts = Store.data.activity.filter { a -> filter == null || a.kind.startsWith(filter!!) || (filter == "book" && a.kind == "reading") || (filter == "media" && a.kind == "watch") }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Aktivite akışı", back = { Nav.back() })
        PillRow(listOf<String?>(null, "task", "habit", "book", "media", "focus"), filter, { when (it) { null -> "Tümü"; "task" -> "Görev"; "habit" -> "Alışkanlık"; "book" -> "Okuma"; "media" -> "İzleme"; else -> "Odak" } }) { filter = it }
        if (acts.isEmpty()) Empty(Icons.Rounded.Bolt, "Henüz hareket yok", "Yaptıkların burada zaman sırasıyla listelenir.")
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            acts.groupBy { Fmt.dayOf(it.at) }.forEach { (day, l) ->
                item(key = "d$day") { Text(dayLabel(day) ?: "", style = Label, color = Muted, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) }
                items(l, key = { it.id }) { ActivityRow(it) }
            }
        }
    }
}

// ============================ Çöp kutusu ============================
@Composable
fun TrashScreen() {
    val items = Store.data.trash.sortedByDescending { it.at }
    var empty by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Çöp kutusu", back = { Nav.back() }) { if (items.isNotEmpty()) TextButton(onClick = { empty = true }) { Text("Boşalt", color = RC.Red) } }
        Text("Silinenler 30 gün burada kalır, sonra kalıcı olarak silinir.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
        val gs = Store.data.gunluk.filter { it.sil != null && (it.title + it.body).isNotBlank() }; val hs = Store.data.butce.kalem.filter { it.sil != null }; val bs = Store.data.borc.filter { it.sil != null }
        if (items.isEmpty() && gs.isEmpty() && hs.isEmpty() && bs.isEmpty()) Empty(Icons.Rounded.DeleteOutline, "Çöp kutusu boş", "Silinen kayıtlar burada görünür.")
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            val satir: @Composable (String, String, () -> Unit) -> Unit = { ad, alt, geri -> RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 12.dp) { Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(ad, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(alt, color = Muted, fontSize = 13.sp) }
                TextButton(onClick = { geri(); Snack.show("Geri alındı") }) { Text("Geri al") } } } }
            items(gs, key = { "g" + it.id }) { g -> satir(if (Store.s.gunlukKilit) "Günlük kaydı" else g.title.ifBlank { g.body.take(60) }, "Günlük, ${Fmt.day(g.day)}") { GunlukDepo.geriAl(setOf(g.id)) } }
            items(hs, key = { "h" + it.id }) { h -> satir(ButceHesap.tl(h.tutar) + " " + h.not, "Harcama, ${Fmt.day(h.day)}") { ButceHesap.sil(setOf(h.id), true) } }
            items(bs, key = { "b" + it.id }) { b -> satir("${b.kisi}, ${ButceHesap.tl(b.tutar)}", "Borç, ${Fmt.day(b.day)}") { BorcHesap.sil(setOf(b.id), true) } }
            items(items, key = { it.id }) { t ->
                val (ic, c) = kindIcon(t.kind)
                RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(ic, c, 36.dp)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${if (t.kind == LinkKind.DAY) "Not" else t.kind.label} · ${Fmt.stamp(t.at)} · ${30 - ((now() - t.at) / 86_400_000).toInt()} gün kaldı", color = Muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { Store.restoreTrash(t); Snack.show("Geri alındı") }) { Text("Geri al") }
                    }
                }
            }
        }
    }
    if (empty) Confirm("Çöp kutusunu boşalt", "${items.size} kayıt kalıcı olarak silinecek. Bu geri alınamaz.", confirm = "Kalıcı sil", onDismiss = { empty = false }) { Store.update { it.copy(trash = emptyList()) } }
}
