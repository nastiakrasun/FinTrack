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
[Route("api/categories")]
public class CategoriesController(ApplicationDbContext db) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<IReadOnlyList<CategoryResponse>>> Get(CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var categories = await db.Categories
            .Where(category => category.UserId == null || category.UserId == userId)
            .OrderBy(category => category.Type)
            .ThenBy(category => category.Name)
            .Select(category => CategoryResponse.FromEntity(category))
            .ToListAsync(cancellationToken);
        return Ok(categories);
    }

    [HttpPost]
    public async Task<ActionResult<CategoryResponse>> Create(
        CategoryRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var name = request.Name.Trim();
        if (name.Length == 0)
            return BadRequest(new { error = "Category name cannot be empty." });

        var normalizedName = name.ToUpperInvariant();
        var exists = await db.Categories.AnyAsync(category =>
            (category.UserId == null || category.UserId == userId) &&
            category.NormalizedName == normalizedName,
            cancellationToken);
        if (exists)
            return Conflict(new { error = "A category with this name already exists." });

        var category = new FinancialCategory
        {
            Id = Guid.NewGuid(),
            UserId = userId,
            Name = name,
            NormalizedName = normalizedName,
            Type = request.Type!.Value
        };
        db.Categories.Add(category);
        try
        {
            await db.SaveChangesAsync(cancellationToken);
        }
        catch (DbUpdateException ex) when (IsCategoryNameConflict(ex))
        {
            return Conflict(new { error = "A category with this name already exists." });
        }

        var response = CategoryResponse.FromEntity(category);
        return CreatedAtAction(nameof(Get), response);
    }

    [HttpPut("{id:guid}")]
    public async Task<ActionResult<CategoryResponse>> Update(
        Guid id,
        CategoryRequest request,
        CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var category = await db.Categories.SingleOrDefaultAsync(
            item => item.Id == id && item.UserId == userId, cancellationToken);
        if (category is null)
            return NotFound();

        var name = request.Name.Trim();
        if (name.Length == 0)
            return BadRequest(new { error = "Category name cannot be empty." });
        if (category.Type != request.Type!.Value &&
            (await db.Transactions.AnyAsync(item => item.CategoryId == id, cancellationToken)
             || await db.Budgets.AnyAsync(item => item.CategoryId == id, cancellationToken)
             || await db.RecurringTransactions.AnyAsync(item => item.CategoryId == id, cancellationToken)))
            return Conflict(new { error = "The category type cannot change while it is in use." });

        var normalizedName = name.ToUpperInvariant();
        var exists = await db.Categories.AnyAsync(item =>
            (item.UserId == null || item.UserId == userId) &&
            item.Id != id && item.NormalizedName == normalizedName,
            cancellationToken);
        if (exists)
            return Conflict(new { error = "A category with this name already exists." });

        category.Name = name;
        category.NormalizedName = normalizedName;
        category.Type = request.Type.Value;
        try
        {
            await db.SaveChangesAsync(cancellationToken);
        }
        catch (DbUpdateException ex) when (IsCategoryNameConflict(ex))
        {
            return Conflict(new { error = "A category with this name already exists." });
        }

        return Ok(CategoryResponse.FromEntity(category));
    }

    [HttpDelete("{id:guid}")]
    public async Task<IActionResult> Delete(Guid id, CancellationToken cancellationToken)
    {
        if (!FinanceAccess.TryGetUserId(User, out var userId))
            return Unauthorized();

        var category = await db.Categories.SingleOrDefaultAsync(
            item => item.Id == id && item.UserId == userId, cancellationToken);
        if (category is null)
            return NotFound();

        var isInUse = await db.Transactions.AnyAsync(item => item.CategoryId == id, cancellationToken)
            || await db.Budgets.AnyAsync(item => item.CategoryId == id, cancellationToken)
            || await db.RecurringTransactions.AnyAsync(item => item.CategoryId == id, cancellationToken);
        if (isInUse)
            return Conflict(new { error = "This category is in use and cannot be deleted." });

        db.Categories.Remove(category);
        await db.SaveChangesAsync(cancellationToken);
        return NoContent();
    }

    private static bool IsCategoryNameConflict(DbUpdateException exception) =>
        exception.InnerException is PostgresException
        {
            SqlState: PostgresErrorCodes.UniqueViolation,
            ConstraintName: "IX_Categories_UserId_NormalizedName"
                or "IX_Categories_NormalizedName"
        };
}
