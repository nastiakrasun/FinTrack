using FinTrack.Api.Models;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Identity.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore;

namespace FinTrack.Api.Data;

public class ApplicationDbContext(DbContextOptions<ApplicationDbContext> options)
    : IdentityDbContext<ApplicationUser, IdentityRole<Guid>, Guid>(options)
{
    public DbSet<FinancialCategory> Categories => Set<FinancialCategory>();
    public DbSet<FinancialTransaction> Transactions => Set<FinancialTransaction>();
    public DbSet<MonthlyBudget> Budgets => Set<MonthlyBudget>();
    public DbSet<RecurringTransaction> RecurringTransactions => Set<RecurringTransaction>();

    protected override void OnModelCreating(ModelBuilder builder)
    {
        base.OnModelCreating(builder);
        builder.Entity<ApplicationUser>(entity =>
        {
            entity.Property(user => user.DisplayName).HasMaxLength(100);
            entity.Property(user => user.CreatedAtUtc).IsRequired();
            entity.HasIndex(user => user.NormalizedEmail).HasDatabaseName("EmailIndex").IsUnique();
        });
        builder.Entity<FinancialCategory>(entity =>
        {
            entity.Property(category => category.Name).HasMaxLength(50).IsRequired();
            entity.Property(category => category.NormalizedName).HasMaxLength(50).IsRequired();
            entity.Property(category => category.Type).HasConversion<string>().HasMaxLength(16);
            entity.HasOne(category => category.User).WithMany()
                .HasForeignKey(category => category.UserId).OnDelete(DeleteBehavior.Cascade);
            entity.HasIndex(category => category.NormalizedName).IsUnique()
                .HasFilter("\"UserId\" IS NULL");
            entity.HasIndex(category => new { category.UserId, category.NormalizedName }).IsUnique()
                .HasFilter("\"UserId\" IS NOT NULL");
            entity.HasData(DefaultFinancialCategories.All);
        });
        builder.Entity<FinancialTransaction>(entity =>
        {
            entity.Property(transaction => transaction.Description).HasMaxLength(100).IsRequired();
            entity.Property(transaction => transaction.Type).HasConversion<string>().HasMaxLength(16);
            entity.ToTable(table => table.HasCheckConstraint(
                "CK_Transactions_AmountMinorUnits_Positive", "\"AmountMinorUnits\" > 0"));
            entity.HasOne(transaction => transaction.User).WithMany()
                .HasForeignKey(transaction => transaction.UserId).OnDelete(DeleteBehavior.Cascade);
            entity.HasOne(transaction => transaction.Category).WithMany()
                .HasForeignKey(transaction => transaction.CategoryId).OnDelete(DeleteBehavior.Restrict);
            entity.HasOne(transaction => transaction.RecurringTransaction).WithMany()
                .HasForeignKey(transaction => transaction.RecurringTransactionId).OnDelete(DeleteBehavior.SetNull);
            entity.HasIndex(transaction => new { transaction.UserId, transaction.Date });
            entity.HasIndex(transaction => new
            {
                transaction.RecurringTransactionId,
                transaction.RecurrenceOccurrenceDate
            }).IsUnique().HasFilter("\"RecurringTransactionId\" IS NOT NULL");
        });
        builder.Entity<MonthlyBudget>(entity =>
        {
            entity.ToTable(table =>
            {
                table.HasCheckConstraint("CK_Budgets_Month_Range", "\"Month\" BETWEEN 1 AND 12");
                table.HasCheckConstraint("CK_Budgets_LimitMinorUnits_Positive", "\"LimitMinorUnits\" > 0");
            });
            entity.HasOne(budget => budget.User).WithMany()
                .HasForeignKey(budget => budget.UserId).OnDelete(DeleteBehavior.Cascade);
            entity.HasOne(budget => budget.Category).WithMany()
                .HasForeignKey(budget => budget.CategoryId).OnDelete(DeleteBehavior.Restrict);
            entity.HasIndex(budget => new { budget.UserId, budget.CategoryId, budget.Year, budget.Month })
                .IsUnique();
        });
        builder.Entity<RecurringTransaction>(entity =>
        {
            entity.Property(schedule => schedule.Description).HasMaxLength(100).IsRequired();
            entity.Property(schedule => schedule.Type).HasConversion<string>().HasMaxLength(16);
            entity.Property(schedule => schedule.Frequency).HasConversion<string>().HasMaxLength(16);
            entity.ToTable(table =>
            {
                table.HasCheckConstraint("CK_RecurringTransactions_AmountMinorUnits_Positive",
                    "\"AmountMinorUnits\" > 0");
                table.HasCheckConstraint("CK_RecurringTransactions_Interval_Positive", "\"Interval\" > 0");
            });
            entity.HasOne(schedule => schedule.User).WithMany()
                .HasForeignKey(schedule => schedule.UserId).OnDelete(DeleteBehavior.Cascade);
            entity.HasOne(schedule => schedule.Category).WithMany()
                .HasForeignKey(schedule => schedule.CategoryId).OnDelete(DeleteBehavior.Restrict);
            entity.HasIndex(schedule => new { schedule.IsActive, schedule.NextOccurrenceDate });
            entity.HasIndex(schedule => new { schedule.UserId, schedule.CreatedAtUtc });
        });
    }
}
