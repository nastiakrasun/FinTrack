namespace FinTrack.Api.Models;

public class FinancialTransaction
{
    public Guid Id { get; set; }
    public Guid UserId { get; set; }
    public ApplicationUser? User { get; set; }
    public Guid CategoryId { get; set; }
    public FinancialCategory? Category { get; set; }
    public string Description { get; set; } = "";
    public long AmountMinorUnits { get; set; }
    public TransactionType Type { get; set; }
    public DateOnly Date { get; set; }
    public DateTime CreatedAtUtc { get; set; } = DateTime.UtcNow;
    public DateTime UpdatedAtUtc { get; set; } = DateTime.UtcNow;
    public Guid? RecurringTransactionId { get; set; }
    public DateOnly? RecurrenceOccurrenceDate { get; set; }
    public RecurringTransaction? RecurringTransaction { get; set; }
}
