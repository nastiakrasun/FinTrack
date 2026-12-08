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
[Route("api/recurring-transactions")]
public class RecurringTransactionsController(ApplicationDbContext db) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<IReadOnlyList<RecurringTransactionResponse>>> Get(
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var schedules = await db.RecurringTransactions
            .Where(schedule => schedule.UserId == userId)
            .Include(schedule => schedule.Category)
            .OrderBy(schedule => schedule.NextOccurrenceDate)
            .Select(schedule => RecurringTransactionResponse.FromEntity(schedule))
            .ToListAsync(cancellationToken);
        return Ok(schedules);
    }

    [HttpGet("{id:guid}")]
    public async Task<ActionResult<RecurringTransactionResponse>> GetById(
        Guid id,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var schedule = await db.RecurringTransactions
            .Include(item => item.Category)
            .SingleOrDefaultAsync(item => item.Id == id && item.UserId == userId, cancellationToken);
        return schedule is null ? NotFound() : Ok(RecurringTransactionResponse.FromEntity(schedule));
    }

    [HttpPost]
    public async Task<ActionResult<RecurringTransactionResponse>> Create(
        RecurringTransactionRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();
        if (request.EndDate < request.StartDate)
            return BadRequest(new { error = "EndDate must be on or after StartDate." });

        var category = await FinanceAccess.FindAvailableCategoryAsync(
            db, userId, request.CategoryId!.Value, request.Type!.Value, cancellationToken);
        if (category is null)
            return BadRequest(new { error = "Choose an available category matching the transaction type." });

        var now = DateTime.UtcNow;
        var schedule = new RecurringTransaction
        {
            Id = Guid.NewGuid(),
            UserId = userId,
            CategoryId = category.Id,
            Category = category,
            Description = request.Description.Trim(),
            AmountMinorUnits = request.AmountMinorUnits,
            Type = request.Type.Value,
            Frequency = request.Frequency!.Value,
            Interval = request.Interval,
            StartDate = request.StartDate!.Value,
            NextOccurrenceDate = request.StartDate.Value,
            EndDate = request.EndDate,
            IsActive = true,
            CreatedAtUtc = now,
            UpdatedAtUtc = now
        };
        db.RecurringTransactions.Add(schedule);
        await db.SaveChangesAsync(cancellationToken);
        return CreatedAtAction(nameof(GetById), new { id = schedule.Id },
            RecurringTransactionResponse.FromEntity(schedule));
    }

    [HttpPut("{id:guid}")]
    public async Task<ActionResult<RecurringTransactionResponse>> Update(
        Guid id,
        RecurringTransactionRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();
        if (request.EndDate < request.StartDate)
            return BadRequest(new { error = "EndDate must be on or after StartDate." });

        var schedule = await db.RecurringTransactions
            .Include(item => item.Category)
            .SingleOrDefaultAsync(item => item.Id == id && item.UserId == userId, cancellationToken);
        if (schedule is null)
            return NotFound();

        var category = await FinanceAccess.FindAvailableCategoryAsync(
            db, userId, request.CategoryId!.Value, request.Type!.Value, cancellationToken);
        if (category is null)
            return BadRequest(new { error = "Choose an available category matching the transaction type." });

        schedule.CategoryId = category.Id;
        schedule.Category = category;
        schedule.Description = request.Description.Trim();
        schedule.AmountMinorUnits = request.AmountMinorUnits;
        schedule.Type = request.Type.Value;
        schedule.Frequency = request.Frequency!.Value;
        schedule.Interval = request.Interval;
        schedule.StartDate = request.StartDate!.Value;
        schedule.NextOccurrenceDate = schedule.NextOccurrenceDate > request.StartDate.Value
            ? schedule.NextOccurrenceDate
            : request.StartDate.Value;
        schedule.EndDate = request.EndDate;
        schedule.IsActive = request.EndDate is null || request.EndDate.Value >= schedule.NextOccurrenceDate;
        schedule.UpdatedAtUtc = DateTime.UtcNow;
        await db.SaveChangesAsync(cancellationToken);
        return Ok(RecurringTransactionResponse.FromEntity(schedule));
    }

    [HttpDelete("{id:guid}")]
    public async Task<IActionResult> Delete(Guid id, CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var schedule = await db.RecurringTransactions.SingleOrDefaultAsync(
            item => item.Id == id && item.UserId == userId, cancellationToken);
        if (schedule is null)
            return NotFound();

        db.RecurringTransactions.Remove(schedule);
        await db.SaveChangesAsync(cancellationToken);
        return NoContent();
    }
}
