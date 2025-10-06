package com.nouzen.siaprak.guru.fragment.bimbingan

data class Student(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val className: String = "",
    val major: String = "", // jurusan
    val teacherId: String = "",
    val teacherName: String = "",
    val dudiId: String = "",
    val dudiName: String = "",
    val password: String = ""
)