package tiome.denismedia.com.data

import com.google.firebase.firestore.FirebaseFirestore

/** Same named database as tiomeApi and the server-side registration service. */
object NativeFirestore {
    const val DATABASE_ID = tiome.denismedia.com.BuildConfig.FIRESTORE_DATABASE_ID
    fun instance(): FirebaseFirestore = FirebaseFirestore.getInstance(DATABASE_ID)
}
