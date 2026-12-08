namespace FinTrack.Api.Models;

public enum TransactionType
{
    Expense,
    Income
}

public class FinancialCategory
{
    public Guid Id { get; set; }
    public Guid? UserId { get; set; }
    public ApplicationUser? User { get; set; }
    public string Name { get; set; } = "";
    public string NormalizedName { get; set; } = "";
    public TransactionType Type { get; set; }
    public bool IsSystem { get; set; }
    public DateTime CreatedAtUtc { get; set; } = DateTime.UtcNow;
}

public static class DefaultFinancialCategories
{
    public static readonly IReadOnlyList<FinancialCategory> All =
    [
        Create("00000000-0000-0000-0000-000000000001", "Продукти", TransactionType.Expense),
        Create("00000000-0000-0000-0000-000000000002", "Транспорт", TransactionType.Expense),
        Create("00000000-0000-0000-0000-000000000003", "Підписки", TransactionType.Expense),
        Create("00000000-0000-0000-0000-000000000004", "Зарплата", TransactionType.Income),
        Create("00000000-0000-0000-0000-000000000005", "Пальне", TransactionType.Expense),
        Create("00000000-0000-0000-0000-000000000006", "Розваги", TransactionType.Expense),
        Create("00000000-0000-0000-0000-000000000007", "Інше", TransactionType.Expense)
    ];

    private static FinancialCategory Create(string id, string name, TransactionType type) => new()
    {
        Id = Guid.Parse(id),
        Name = name,
        NormalizedName = name.ToUpperInvariant(),
        Type = type,
        IsSystem = true,
        CreatedAtUtc = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc)
    };
}
