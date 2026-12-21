package ai.mirsad

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/** مخزن الإصدارات السابقة: ملفات المزودين المشفرة والاختصارات المحفوظة تبقى بلا فقد. */
val Context.store by preferencesDataStore("local")
val assistant = stringPreferencesKey("assistant")
val wake = stringPreferencesKey("wake")
val history = stringPreferencesKey("history")
val saveLog = booleanPreferencesKey("saveLog")
val dialect = stringPreferencesKey("voiceLocale")
val language = booleanPreferencesKey("arabic")
