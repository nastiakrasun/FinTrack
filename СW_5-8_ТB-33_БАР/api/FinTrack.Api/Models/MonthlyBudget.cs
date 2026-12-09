namespace FinTrack.Api.Models;

public class MonthlyBudget
{
    public Guid Id { get; set; }
    public Guid UserId { get; set; }
    public ApplicationUser? User { get; set; }
    public Guid CategoryId { get; set; }
    public FinancialCategory? Category { get; set; }
    public int Year { get; set; }
    public int Month { get; set; }
    public long LimitMinorUnits { get; set; }
    public DateTime CreatedAtUtc { get; set; } = DateTime.UtcNow;
    public DateTime UpdatedAtUtc { get; set; } = DateTime.UtcNow;
}
