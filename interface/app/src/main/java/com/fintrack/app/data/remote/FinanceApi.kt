package com.fintrack.app.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class CategoryDto(
    val id: String,
    val name: String,
    val type: String,
    val isSystem: Boolean
)

data class CategoryRequestDto(val name: String, val type: String)

data class TransactionDto(
    val id: String,
    val description: String,
    val amountMinorUnits: Long,
    val type: String,
    val categoryId: String,
    val date: String
)

data class TransactionRequestDto(
    val description: String,
    val amountMinorUnits: Long,
    val type: String,
    val categoryId: String,
    val date: String
)

data class TransactionPageDto(
    val items: List<TransactionDto>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Int
)

data class BudgetDto(
    val id: String,
    val categoryId: String,
    val year: Int,
    val month: Int,
    val limitMinorUnits: Long,
    val spentMinorUnits: Long,
    val remainingMinorUnits: Long
)

data class BudgetRequestDto(
    val year: Int,
    val month: Int,
    val limitMinorUnits: Long
)

data class RecurringTransactionDto(
    val id: String,
    val description: String,
    val amountMinorUnits: Long,
    val type: String,
    val categoryId: String,
    val frequency: String,
    val interval: Int,
    val startDate: String,
    val endDate: String?,
    val nextOccurrenceDate: String?,
    val isActive: Boolean
)

data class RecurringTransactionRequestDto(
    val description: String,
    val amountMinorUnits: Long,
    val type: String,
    val categoryId: String,
    val frequency: String,
    val interval: Int,
    val startDate: String,
    val endDate: String?
)

data class ExpenseByCategoryDto(
    val categoryId: String,
    val categoryName: String,
    val amountMinorUnits: Long
)

data class StatisticsDto(
    val from: String,
    val to: String,
    val incomeMinorUnits: Long,
    val expensesMinorUnits: Long,
    val balanceMinorUnits: Long,
    val expensesByCategory: List<ExpenseByCategoryDto>
)

interface FinanceApi {
    @GET("api/categories")
    suspend fun categories(): Response<List<CategoryDto>>

    @POST("api/categories")
    suspend fun createCategory(@Body request: CategoryRequestDto): Response<CategoryDto>

    @PUT("api/categories/{id}")
    suspend fun updateCategory(@Path("id") id: String, @Body request: CategoryRequestDto): Response<CategoryDto>

    @DELETE("api/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: String): Response<Unit>

    @GET("api/transactions")
    suspend fun transactions(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("type") type: String? = null,
        @Query("categoryId") categoryId: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 100
    ): Response<TransactionPageDto>

    @GET("api/transactions/{id}")
    suspend fun transaction(@Path("id") id: String): Response<TransactionDto>

    @POST("api/transactions")
    suspend fun createTransaction(@Body request: TransactionRequestDto): Response<TransactionDto>

    @PUT("api/transactions/{id}")
    suspend fun updateTransaction(@Path("id") id: String, @Body request: TransactionRequestDto): Response<TransactionDto>

    @DELETE("api/transactions/{id}")
    suspend fun deleteTransaction(@Path("id") id: String): Response<Unit>

    @GET("api/budgets")
    suspend fun budgets(@Query("year") year: Int, @Query("month") month: Int): Response<List<BudgetDto>>

    @PUT("api/budgets/{categoryId}")
    suspend fun saveBudget(
        @Path("categoryId") categoryId: String,
        @Body request: BudgetRequestDto
    ): Response<BudgetDto>

    @DELETE("api/budgets/{id}")
    suspend fun deleteBudget(@Path("id") id: String): Response<Unit>

    @GET("api/recurring-transactions")
    suspend fun recurringTransactions(): Response<List<RecurringTransactionDto>>

    @GET("api/recurring-transactions/{id}")
    suspend fun recurringTransaction(@Path("id") id: String): Response<RecurringTransactionDto>

    @POST("api/recurring-transactions")
    suspend fun createRecurringTransaction(
        @Body request: RecurringTransactionRequestDto
    ): Response<RecurringTransactionDto>

    @PUT("api/recurring-transactions/{id}")
    suspend fun updateRecurringTransaction(
        @Path("id") id: String,
        @Body request: RecurringTransactionRequestDto
    ): Response<RecurringTransactionDto>

    @DELETE("api/recurring-transactions/{id}")
    suspend fun deleteRecurringTransaction(@Path("id") id: String): Response<Unit>

    @GET("api/statistics")
    suspend fun statistics(
        @Query("from") from: String,
        @Query("to") to: String
    ): Response<StatisticsDto>
}
