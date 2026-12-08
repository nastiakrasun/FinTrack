using FinTrack.Api.Data;
using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace FinTrack.Api.Services;

public sealed class RecurringTransactionsWorker(
    IServiceScopeFactory scopeFactory,
    ILogger<RecurringTransactionsWorker> logger) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(1));
        while (await timer.WaitForNextTickAsync(stoppingToken))
        {
            try
            {
                await using var scope = scopeFactory.CreateAsyncScope();
                var processor = scope.ServiceProvider.GetRequiredService<RecurringTransactionsProcessor>();
                var count = await processor.ProcessDueAsync(DateOnly.FromDateTime(DateTime.UtcNow), stoppingToken);
                if (count > 0)
                    logger.LogInformation("Created {Count} due recurring transactions.", count);
            }
            catch (NpgsqlException exception) when (!stoppingToken.IsCancellationRequested)
            {
                logger.LogError(exception, "Could not process recurring transactions; retrying next minute.");
            }
            catch (DbUpdateException exception) when (!stoppingToken.IsCancellationRequested)
            {
                logger.LogError(exception, "Could not save recurring transactions; retrying next minute.");
            }
        }
    }
}
