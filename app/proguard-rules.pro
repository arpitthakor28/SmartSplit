# Keep Room entities & generated classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# Keep Hilt generated components
-dontwarn dagger.hilt.**
