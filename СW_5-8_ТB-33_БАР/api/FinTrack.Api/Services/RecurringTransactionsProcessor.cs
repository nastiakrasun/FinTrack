using FinTrack.Api.Data;
using FinTrack.Api.Models;
using Microsoft.EntityFrameworkCore;

namespace FinTrack.Api.Services;

public sealed class RecurringTransactionsProcessor(ApplicationDbContext db)
{
    public const int MaxOccurrencesPerRun = 100;

    public async Task<int> ProcessDueAsync(DateOnly today, CancellationToken cancellationToken)
    {
        var processed = 0;
        var examined = 0;
        while (examined < MaxOccurrencesPerRun)
        {
            await using var dbTransaction = await db.Database.BeginTransactionAsync(cancellationToken);
            var schedule = await db.RecurringTransactions
                .FromSqlInterpolated($"""
                    SELECT * FROM "RecurringTransactions"
                    WHERE "IsActive" = TRUE AND "NextOccurrenceDate" <= {today}
                    ORDER BY "NextOccurrenceDate", "Id"
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED
                    """)
                .FirstOrDefaultAsync(cancellationToken);
            if (schedule is null)
            {
                await dbTransaction.RollbackAsync(cancellationToken);
                break;
            }
            examined++;

            var occurrenceDate = schedule.NextOccurrenceDate;
            if (schedule.EndDate is not null && occurrenceDate > schedule.EndDate.Value)
            {
                schedule.IsActive = false;
                schedule.UpdatedAtUtc = DateTime.UtcNow;
                await db.SaveChangesAsync(cancellationToken);
                await dbTransaction.CommitAsync(cancellationToken);
                continue;
            }

            db.Transactions.Add(new FinancialTransaction
            {
                Id = Guid.NewGuid(),
                UserId = schedule.UserId,
                CategoryId = schedule.CategoryId,
                Description = schedule.Description,
                AmountMinorUnits = schedule.AmountMinorUnits,
                Type = schedule.Type,
                Date = occurrenceDate,
                RecurringTransactionId = schedule.Id,
                RecurrenceOccurrenceDate = occurrenceDate
            });

            var nextOccurrence = GetNextOccurrence(schedule, occurrenceDate);
            if (nextOccurrence is null ||
                schedule.EndDate is not null && nextOccurrence.Value > schedule.EndDate.Value)
            {
                schedule.IsActive = false;
            }
            else
            {
                schedule.NextOccurrenceDate = nextOccurrence.Value;
            }

            schedule.UpdatedAtUtc = DateTime.UtcNow;
            await db.SaveChangesAsync(cancellationToken);
            await dbTransaction.CommitAsync(cancellationToken);
            processed++;
        }

        return processed;
    }

    private static DateOnly? GetNextOccurrence(RecurringTransaction schedule, DateOnly current)
    {
        try
        {
            return schedule.Frequency switch
            {
                RecurrenceFrequency.Daily => current.AddDays(schedule.Interval),
                RecurrenceFrequency.Weekly => current.AddDays(checked(schedule.Interval * 7)),
                RecurrenceFrequency.Monthly => AddMonthsKeepingAnchor(current, schedule.StartDate, schedule.Interval),
                RecurrenceFrequency.Yearly => AddYearsKeepingAnchor(current, schedule.StartDate, schedule.Interval),
                _ => throw new InvalidOperationException($"Unsupported recurrence frequency: {schedule.Frequency}.")
            };
        }
        catch (ArgumentOutOfRangeException)
        {
            return null;
        }
        catch (OverflowException)
        {
            return null;
        }
    }

    private static DateOnly AddMonthsKeepingAnchor(DateOnly current, DateOnly anchor, int interval)
    {
        var targetMonth = new DateOnly(current.Year, current.Month, 1).AddMonths(interval);
        var day = Math.Min(anchor.Day, DateTime.DaysInMonth(targetMonth.Year, targetMonth.Month));
        return new DateOnly(targetMonth.Year, targetMonth.Month, day);
    }

    private static DateOnly AddYearsKeepingAnchor(DateOnly current, DateOnly anchor, int interval)
    {
        var year = checked(current.Year + interval);
        var day = Math.Min(anchor.Day, DateTime.DaysInMonth(year, anchor.Month));
        return new DateOnly(year, anchor.Month, day);
    }
}
