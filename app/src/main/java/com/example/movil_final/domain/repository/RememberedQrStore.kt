package com.example.movil_final.domain.repository

import com.example.movil_final.domain.model.RememberedQr

interface RememberedQrStore {
    fun restore(): RememberedQr?
    fun remember(value: RememberedQr?)
}
