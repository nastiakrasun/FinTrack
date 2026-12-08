using FinTrack.Api.Data;
using FinTrack.Api.DTOs;
using FinTrack.Api.Models;
using FinTrack.Api.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace FinTrack.Api.Controllers;

[ApiController]
[Authorize]
[Route("api/budgets")]
public class BudgetsController(ApplicationDbContext db) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<IReadOnlyList<BudgetResponse>>> Get(
        [FromQuery] int? year,
        [FromQuery] int? month,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();
        if (year.HasValue != month.HasValue)
            return BadRequest(new { error = "Provide both year and month, or neither." });
        if (year is < 2000 or > 9999 || month is < 1 or > 12)
            return BadRequest(new { error = "Provide a valid year and month." });

        var currentUtc = DateTime.UtcNow;
        var targetYear = year ?? currentUtc.Year;
        var targetMonth = month ?? currentUtc.Month;
        var budgets = await db.Budgets
            .Where(budget => budget.UserId == userId &&
                             budget.Year == targetYear && budget.Month == targetMonth)
            .Include(budget => budget.Category)
            .OrderBy(budget => budget.Category!.Name)
            .ToListAsync(cancellationToken);
        var firstDay = new DateOnly(targetYear, targetMonth, 1);
        var lastDay = new DateOnly(targetYear, targetMonth, DateTime.DaysInMonth(targetYear, targetMonth));
        var spentByCategory = await db.Transactions
            .Where(transaction => transaction.UserId == userId &&
                                  transaction.Type == TransactionType.Expense &&
                                  transaction.Date >= firstDay &&
                                  transaction.Date <= lastDay)
            .GroupBy(transaction => transaction.CategoryId)
            .Select(group => new
            {
                CategoryId = group.Key,
                AmountMinorUnits = group.Sum(transaction => transaction.AmountMinorUnits)
            })
            .ToDictionaryAsync(item => item.CategoryId, item => item.AmountMinorUnits, cancellationToken);
        return Ok(budgets.Select(budget => BudgetResponse.FromEntity(
            budget, spentByCategory.GetValueOrDefault(budget.CategoryId))).ToList());
    }

    [HttpPut("{categoryId:guid}")]
    public async Task<ActionResult<BudgetResponse>> Upsert(
        Guid categoryId,
        BudgetRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var category = await FinanceAccess.FindAvailableCategoryAsync(
            db, userId, categoryId, TransactionType.Expense, cancellationToken);
        if (category is null)
            return BadRequest(new { error = "Budgets can only be set for an available expense category." });

        var budget = await db.Budgets.SingleOrDefaultAsync(item =>
            item.UserId == userId && item.CategoryId == categoryId &&
            item.Year == request.Year && item.Month == request.Month,
            cancellationToken);
        var now = DateTime.UtcNow;
        if (budget is null)
        {
            budget = new MonthlyBudget
            {
                Id = Guid.NewGuid(),
                UserId = userId,
                CategoryId = categoryId,
                Category = category,
                Year = request.Year,
                Month = request.Month,
                LimitMinorUnits = request.LimitMinorUnits,
                CreatedAtUtc = now,
                UpdatedAtUtc = now
            };
            db.Budgets.Add(budget);
        }
        else
        {
            budget.LimitMinorUnits = request.LimitMinorUnits;
            budget.UpdatedAtUtc = now;
        }

        try
        {
            await db.SaveChangesAsync(cancellationToken);
        }
        catch (DbUpdateException ex) when (IsBudgetConflict(ex) && db.Entry(budget).State == EntityState.Added)
        {
            db.Entry(budget).State = EntityState.Detached;
            budget = await db.Budgets.SingleAsync(item =>
                item.UserId == userId && item.CategoryId == categoryId &&
                item.Year == request.Year && item.Month == request.Month,
                cancellationToken);
            budget.LimitMinorUnits = request.LimitMinorUnits;
            budget.UpdatedAtUtc = now;
            await db.SaveChangesAsync(cancellationToken);
        }

        if (budget.Category is null)
            budget.Category = category;
        var spent = await GetSpentAsync(userId, categoryId, request.Year, request.Month, cancellationToken);
        return Ok(BudgetResponse.FromEntity(budget, spent));
    }

    [HttpDelete("{id:guid}")]
    public async Task<IActionResult> Delete(Guid id, CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var budget = await db.Budgets.SingleOrDefaultAsync(
            item => item.Id == id && item.UserId == userId, cancellationToken);
        if (budget is null)
            return NotFound();

        db.Budgets.Remove(budget);
        await db.SaveChangesAsync(cancellationToken);
        return NoContent();
    }

    private async Task<long> GetSpentAsync(
        Guid userId,
        Guid categoryId,
        int year,
        int month,
        CancellationToken cancellationToken)
    {
        var firstDay = new DateOnly(year, month, 1);
        var lastDay = new DateOnly(year, month, DateTime.DaysInMonth(year, month));
        return await db.Transactions
            .Where(transaction => transaction.UserId == userId &&
                                  transaction.CategoryId == categoryId &&
                                  transaction.Type == TransactionType.Expense &&
                                  transaction.Date >= firstDay &&
                                  transaction.Date <= lastDay)
            .Select(transaction => (long?)transaction.AmountMinorUnits)
            .SumAsync(cancellationToken)
            ?? 0L;
    }

    private static bool IsBudgetConflict(DbUpdateException exception) =>
        exception.InnerException is PostgresException
        {
            SqlState: PostgresErrorCodes.UniqueViolation,
            ConstraintName: "IX_Budgets_UserId_CategoryId_Year_Month"
        };
}
