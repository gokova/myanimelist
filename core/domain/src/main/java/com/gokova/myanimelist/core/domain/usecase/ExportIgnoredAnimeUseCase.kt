package com.gokova.myanimelist.core.domain.usecase

import com.gokova.myanimelist.core.domain.csv.IgnoredAnimeCsvFormat
import com.gokova.myanimelist.core.domain.repository.IgnoredAnimeRepository
import kotlinx.coroutines.CancellationException
import java.io.OutputStream
import javax.inject.Inject

class ExportIgnoredAnimeUseCase
    @Inject
    constructor(
        private val repository: IgnoredAnimeRepository,
    ) {
        suspend operator fun invoke(outputStream: OutputStream): Result<Int> =
            try {
                val items = repository.getAllIgnoredAnime()
                val csvContent = IgnoredAnimeCsvFormat.serialize(items)
                outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(csvContent)
                    writer.flush()
                }
                Result.success(items.size)
            } catch (ce: CancellationException) {
                throw ce
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                Result.failure(e)
            }
    }
