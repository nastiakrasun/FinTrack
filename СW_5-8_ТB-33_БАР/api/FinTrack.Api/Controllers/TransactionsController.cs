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
[Route("api/transactions")]
public class TransactionsController(ApplicationDbContext db) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<TransactionPageResponse>> Get(
        [FromQuery] DateOnly? from,
        [FromQuery] DateOnly? to,
        [FromQuery] TransactionType? type,
        [FromQuery] Guid? categoryId,
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 50,
        CancellationToken cancellationToken = default)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();
        if (page < 1 || pageSize is < 1 or > 100)
            return BadRequest(new { error = "Page must be positive and pageSize must be between 1 and 100." });
        if (page > int.MaxValue / pageSize)
            return BadRequest(new { error = "Page is too large." });
        if (from > to)
            return BadRequest(new { error = "'from' must be on or before 'to'." });

        var query = db.Transactions.Where(transaction => transaction.UserId == userId);
        if (from.HasValue)
            query = query.Where(transaction => transaction.Date >= from.Value);
        if (to.HasValue)
            query = query.Where(transaction => transaction.Date <= to.Value);
        if (type.HasValue)
            query = query.Where(transaction => transaction.Type == type.Value);
        if (categoryId.HasValue)
            query = query.Where(transaction => transaction.CategoryId == categoryId.Value);

        var totalCount = await query.CountAsync(cancellationToken);
        var items = await query
            .Include(transaction => transaction.Category)
            .OrderByDescending(transaction => transaction.Date)
            .ThenByDescending(transaction => transaction.CreatedAtUtc)
            .ThenByDescending(transaction => transaction.Id)
            .Skip((page - 1) * pageSize)
            .Take(pageSize)
            .Select(transaction => TransactionResponse.FromEntity(transaction))
            .ToListAsync(cancellationToken);

        return Ok(new TransactionPageResponse(items, page, pageSize, totalCount));
    }

    [HttpGet("{id:guid}")]
    public async Task<ActionResult<TransactionResponse>> GetById(Guid id, CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var transaction = await db.Transactions
            .Include(item => item.Category)
            .SingleOrDefaultAsync(item => item.Id == id && item.UserId == userId, cancellationToken);
        return transaction is null ? NotFound() : Ok(TransactionResponse.FromEntity(transaction));
    }

    [HttpPost]
    public async Task<ActionResult<TransactionResponse>> Create(
        TransactionRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var category = await FinanceAccess.FindAvailableCategoryAsync(
            db, userId, request.CategoryId!.Value, request.Type!.Value, cancellationToken);
        if (category is null)
            return BadRequest(new { error = "Choose an available category matching the transaction type." });

        var transaction = new FinancialTransaction
        {
            Id = Guid.NewGuid(),
            UserId = userId,
            CategoryId = category.Id,
            Category = category,
            Description = request.Description.Trim(),
            AmountMinorUnits = request.AmountMinorUnits,
            Type = request.Type.Value,
            Date = request.Date!.Value
        };
        db.Transactions.Add(transaction);
        await db.SaveChangesAsync(cancellationToken);
        return CreatedAtAction(nameof(GetById), new { id = transaction.Id },
            TransactionResponse.FromEntity(transaction));
    }

    [HttpPut("{id:guid}")]
    public async Task<ActionResult<TransactionResponse>> Update(
        Guid id,
        TransactionRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var transaction = await db.Transactions
            .Include(item => item.Category)
            .SingleOrDefaultAsync(item => item.Id == id && item.UserId == userId, cancellationToken);
        if (transaction is null)
            return NotFound();

        var category = await FinanceAccess.FindAvailableCategoryAsync(
            db, userId, request.CategoryId!.Value, request.Type!.Value, cancellationToken);
        if (category is null)
            return BadRequest(new { error = "Choose an available category matching the transaction type." });

        transaction.CategoryId = category.Id;
        transaction.Category = category;
        transaction.Description = request.Description.Trim();
        transaction.AmountMinorUnits = request.AmountMinorUnits;
        transaction.Type = request.Type.Value;
        transaction.Date = request.Date!.Value;
        transaction.UpdatedAtUtc = DateTime.UtcNow;
        await db.SaveChangesAsync(cancellationToken);
        return Ok(TransactionResponse.FromEntity(transaction));
    }

    [HttpDelete("{id:guid}")]
    public async Task<IActionResult> Delete(Guid id, CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var transaction = await db.Transactions.SingleOrDefaultAsync(
            item => item.Id == id && item.UserId == userId, cancellationToken);
        if (transaction is null)
            return NotFound();

        db.Transactions.Remove(transaction);
        await db.SaveChangesAsync(cancellationToken);
        return NoContent();
    }
}
