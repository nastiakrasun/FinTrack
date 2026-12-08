using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using FinTrack.Api.Data;
using FinTrack.Api.Models;
using Microsoft.EntityFrameworkCore;

namespace FinTrack.Api.Services;

public static class FinanceAccess
{
    public static bool TryGetUserId(ClaimsPrincipal principal, out Guid userId) =>
        Guid.TryParse(principal.FindFirstValue(JwtRegisteredClaimNames.Sub), out userId);

    public static Task<FinancialCategory?> FindAvailableCategoryAsync(
        ApplicationDbContext db,
        Guid userId,
        Guid categoryId,
        TransactionType type,
        CancellationToken cancellationToken) =>
        db.Categories.FirstOrDefaultAsync(category =>
            category.Id == categoryId &&
            category.Type == type &&
            (category.UserId == null || category.UserId == userId),
            cancellationToken);
}
