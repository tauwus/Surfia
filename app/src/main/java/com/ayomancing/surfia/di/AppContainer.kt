package com.ayomancing.surfia.di

import android.content.Context
import com.ayomancing.surfia.SurfiaApplication
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.DeviceSession
import com.ayomancing.surfia.data.FamilyRepository

/**
 * The app's single set of dependencies, created once in [SurfiaApplication]. With Firebase
 * configured it holds the Firebase implementations; without google-services.json, the demo ones.
 * Activities, ViewModels, the accessibility service and the messaging service reach it through
 * [Context.appContainer].
 */
interface AppContainer {
    val auth: AuthRepository
    val family: FamilyRepository
    val session: DeviceSession
    val classifier: ContentClassifier

    /** True when running on in-memory sample data (no Firebase project configured). */
    val isDemo: Boolean
}

val Context.appContainer: AppContainer
    get() = (applicationContext as SurfiaApplication).container
