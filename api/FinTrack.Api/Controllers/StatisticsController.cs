using FinTrack.Api.Data;
using FinTrack.Api.DTOs;
using FinTrack.Api.Models;
using FinTrack.Api.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace FinTrack.Api.Controllers;

[ApiController]
[Authorize]
[Route("api/statistics")]
public class StatisticsController(ApplicationDbContext db) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<StatisticsResponse>> Get(
        [FromQuery] DateOnly? from,
        [FromQuery] DateOnly? to,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();
        if (!from.HasValue || !to.HasValue || from > to)
            return BadRequest(new { error = "Provide a valid inclusive 'from' and 'to' date range." });

        var query = db.Transactions.Where(transaction =>
            transaction.UserId == userId &&
            transaction.Date >= from.Value &&
            transaction.Date <= to.Value);

        var income = await query
            .Where(transaction => transaction.Type == TransactionType.Income)
            .Select(transaction => (long?)transaction.AmountMinorUnits)
            .SumAsync(cancellationToken) ?? 0;
        var expenses = await query
            .Where(transaction => transaction.Type == TransactionType.Expense)
            .Select(transaction => (long?)transaction.AmountMinorUnits)
            .SumAsync(cancellationToken) ?? 0;
        var totalsByCategory = await query
            .Where(transaction => transaction.Type == TransactionType.Expense)
            .GroupBy(transaction => transaction.CategoryId)
            .Select(group => new
            {
                CategoryId = group.Key,
                AmountMinorUnits = group.Sum(transaction => transaction.AmountMinorUnits)
            })
            .OrderByDescending(item => item.AmountMinorUnits)
            .ToListAsync(cancellationToken);
        var categoryIds = totalsByCategory.Select(item => item.CategoryId).ToArray();
        var categoryNames = await db.Categories
            .Where(category => categoryIds.Contains(category.Id))
            .ToDictionaryAsync(category => category.Id, category => category.Name, cancellationToken);
        var byCategory = totalsByCategory
            .Select(item => new ExpenseByCategoryResponse(
                item.CategoryId, categoryNames[item.CategoryId], item.AmountMinorUnits))
            .ToList();

        return Ok(new StatisticsResponse(
            from.Value, to.Value, income, expenses, income - expenses, byCategory));
    }
}
