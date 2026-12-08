using System.ComponentModel.DataAnnotations;
using FinTrack.Api.Models;

namespace FinTrack.Api.DTOs;

public static class FinanceValidation
{
    public const long MaxAmountMinorUnits = 100_000_000_000;
}

public sealed class CategoryRequest
{
    [Required, StringLength(50, MinimumLength = 1)]
    public string Name { get; init; } = "";

    [Required, EnumDataType(typeof(TransactionType))]
    public TransactionType? Type { get; init; }
}

public sealed record CategoryResponse(Guid Id, string Name, TransactionType Type, bool IsSystem)
{
    public static CategoryResponse FromEntity(FinancialCategory category) =>
        new(category.Id, category.Name, category.Type, category.IsSystem);
}

public sealed class TransactionRequest
{
    [Required, StringLength(100, MinimumLength = 1)]
    public string Description { get; init; } = "";

    [Range(1, FinanceValidation.MaxAmountMinorUnits)]
    public long AmountMinorUnits { get; init; }

    [Required, EnumDataType(typeof(TransactionType))]
    public TransactionType? Type { get; init; }

    [Required]
    public Guid? CategoryId { get; init; }

    [Required]
    public DateOnly? Date { get; init; }
}

public sealed record TransactionResponse(
    Guid Id,
    string Description,
    long AmountMinorUnits,
    TransactionType Type,
    Guid CategoryId,
    string CategoryName,
    DateOnly Date,
    DateTime CreatedAtUtc,
    DateTime UpdatedAtUtc,
    Guid? RecurringTransactionId)
{
    public static TransactionResponse FromEntity(FinancialTransaction transaction) =>
        new(transaction.Id, transaction.Description, transaction.AmountMinorUnits,
            transaction.Type, transaction.CategoryId, transaction.Category?.Name ?? "",
            transaction.Date, transaction.CreatedAtUtc, transaction.UpdatedAtUtc,
            transaction.RecurringTransactionId);
}

public sealed record TransactionPageResponse(
    IReadOnlyList<TransactionResponse> Items,
    int Page,
    int PageSize,
    int TotalCount);

public sealed class BudgetRequest
{
    [Range(2000, 9999)]
    public int Year { get; init; }

    [Range(1, 12)]
    public int Month { get; init; }

    [Range(1, FinanceValidation.MaxAmountMinorUnits)]
    public long LimitMinorUnits { get; init; }
}

public sealed record BudgetResponse(
    Guid Id,
    Guid CategoryId,
    string CategoryName,
    int Year,
    int Month,
    long LimitMinorUnits,
    long SpentMinorUnits,
    long RemainingMinorUnits,
    DateTime UpdatedAtUtc)
{
    public static BudgetResponse FromEntity(MonthlyBudget budget, long spentMinorUnits = 0) =>
        new(budget.Id, budget.CategoryId, budget.Category?.Name ?? "",
            budget.Year, budget.Month, budget.LimitMinorUnits, spentMinorUnits,
            budget.LimitMinorUnits - spentMinorUnits, budget.UpdatedAtUtc);
}

public sealed class RecurringTransactionRequest
{
    [Required, StringLength(100, MinimumLength = 1)]
    public string Description { get; init; } = "";

    [Range(1, FinanceValidation.MaxAmountMinorUnits)]
    public long AmountMinorUnits { get; init; }

    [Required, EnumDataType(typeof(TransactionType))]
    public TransactionType? Type { get; init; }

    [Required]
    public Guid? CategoryId { get; init; }

    [Required, EnumDataType(typeof(RecurrenceFrequency))]
    public RecurrenceFrequency? Frequency { get; init; }

    [Range(1, 365)]
    public int Interval { get; init; } = 1;

    [Required]
    public DateOnly? StartDate { get; init; }

    public DateOnly? EndDate { get; init; }
}

public sealed record RecurringTransactionResponse(
    Guid Id,
    string Description,
    long AmountMinorUnits,
    TransactionType Type,
    Guid CategoryId,
    string CategoryName,
    RecurrenceFrequency Frequency,
    int Interval,
    DateOnly StartDate,
    DateOnly NextOccurrenceDate,
    DateOnly? EndDate,
    bool IsActive,
    DateTime UpdatedAtUtc)
{
    public static RecurringTransactionResponse FromEntity(RecurringTransaction schedule) =>
        new(schedule.Id, schedule.Description, schedule.AmountMinorUnits, schedule.Type,
            schedule.CategoryId, schedule.Category?.Name ?? "", schedule.Frequency,
            schedule.Interval, schedule.StartDate, schedule.NextOccurrenceDate,
            schedule.EndDate, schedule.IsActive, schedule.UpdatedAtUtc);
}

public sealed record ExpenseByCategoryResponse(Guid CategoryId, string CategoryName, long AmountMinorUnits);

public sealed record StatisticsResponse(
    DateOnly From,
    DateOnly To,
    long IncomeMinorUnits,
    long ExpensesMinorUnits,
    long BalanceMinorUnits,
    IReadOnlyList<ExpenseByCategoryResponse> ExpensesByCategory);
